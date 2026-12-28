"""Font definition builder for slimefun:gui (moved from generate.py).

Glyph allocation (art direction section 4.7):
  U+E000-E0FF  layout windows
  U+E100-E11F  icons
  U+E120-E12B  tier pips T0-T11
  U+F800-F8FF  spacers
"""
import json


def build_font(kinds, icons, pips=None):
    font = {"providers": []}
    space_adv = {}
    NEG_BASE = 0xF800
    for i in range(8):
        space_adv[chr(NEG_BASE + i)] = -(1 << i)
    space_adv[chr(NEG_BASE + 8)] = 1
    font["providers"].append({"type": "space", "advances": space_adv})

    for idx, kind in enumerate(kinds):
        font["providers"].append({
            "type": "bitmap",
            "file": "slimefun:gui/%s_9x6.png" % kind,
            "ascent": 13,
            "height": 222,
            "chars": [chr(0xE000 + idx)]})
        font["providers"].append({
            "type": "bitmap",
            "file": "slimefun:gui/%s_9x3.png" % kind,
            "ascent": 13,
            "height": 168,
            "chars": [chr(0xE020 + idx)]})
        font["providers"].append({
            "type": "bitmap",
            "file": "slimefun:gui/%s_9x1.png" % kind,
            "ascent": 13,
            "height": 132,
            "chars": [chr(0xE040 + idx)]})
        for rows, base in ((2, 0xE060), (4, 0xE080), (5, 0xE0A0)):
            font["providers"].append({
                "type": "bitmap",
                "file": "slimefun:gui/%s_9x%d.png" % (kind, rows),
                "ascent": 13,
                "height": 222 - (6 - rows) * 18,
                "chars": [chr(base + idx)]})

    for i, name in enumerate(icons):
        font["providers"].append({
            "type": "bitmap",
            "file": "slimefun:gui/icon_%s.png" % name,
            "ascent": 8,
            "height": 8,
            "chars": [chr(0xE100 + i)]})

    if pips:
        for tier in range(12):
            font["providers"].append({
                "type": "bitmap",
                "file": "slimefun:gui/pip_t%d.png" % tier,
                "ascent": 3,
                "height": 3,
                "chars": [chr(0xE120 + tier)]})
    return font


def write_font(out, font):
    with open(out + "/assets/slimefun/font/gui.json", "w") as f:
        json.dump(font, f)
