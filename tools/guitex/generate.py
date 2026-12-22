"""Generates modern computer-style GUI textures + font definition for the
slimefun merged resource pack. Textures sized to the exact vanilla container
pixel layouts; glyphs referenced from menu titles via negative-space shifts."""
import json, os
from PIL import Image, ImageDraw

OUT = os.path.dirname(os.path.abspath(__file__)) + "/out"
os.makedirs(OUT + "/assets/slimefun/textures/gui", exist_ok=True)
os.makedirs(OUT + "/assets/slimefun/font", exist_ok=True)

# ---- palette: dark terminal theme ----
BG = (18, 20, 26, 255)          # deep blue-black window
PANEL = (30, 34, 44, 255)       # interior screen surface
BEZEL = (10, 11, 15, 255)       # outer edge
ACCENT = (0, 200, 220, 255)     # cyan accent
SLOT_DARK = (12, 13, 18, 255)   # slot well
SLOT_HI = (70, 78, 96, 255)     # slot highlight edge
TEXTBAR = (24, 27, 35, 255)

def slot(d, x, y):
    """draw one 18x18 slot well at pixel x,y (slot grid origin)"""
    d.rectangle([x, y, x + 17, y + 17], fill=SLOT_DARK)
    d.line([x, y, x + 17, y], fill=SLOT_HI)
    d.line([x, y, x, y + 17], fill=SLOT_HI)

def base_window(w, h):
    img = Image.new("RGBA", (w, h), BG)
    d = ImageDraw.Draw(img)
    # bezel frame
    d.rectangle([0, 0, w - 1, h - 1], outline=BEZEL, width=2)
    # title bar
    d.rectangle([2, 2, w - 3, 14], fill=TEXTBAR)
    d.line([2, 14, w - 3, 14], fill=ACCENT)
    # interior screen
    d.rectangle([4, 16, w - 5, h - 86], fill=PANEL)
    return img, d

def machine_9x6():
    """176x222 generic 9x6: chest rows at y=18..107, player inv y=140..207, hotbar 208+"""
    img, d = base_window(176, 222)
    # chest slot grid 9x6 starting (8,18)
    for row in range(6):
        for col in range(9):
            slot(d, 7 + col * 18, 17 + row * 18)
    # player inventory 9x3 at (8,140)
    for row in range(3):
        for col in range(9):
            slot(d, 7 + col * 18, 139 + row * 18)
    # hotbar at y=198+
    for col in range(9):
        slot(d, 7 + col * 18, 197)
    img.save(OUT + "/assets/slimefun/textures/gui/machine_9x6.png")

machine_9x6()

# ---- font json: bitmap glyphs + negative spaces ----
# space provider: negative advances for horizontal shifting. we encode shifts
# as powers of two in private-use chars so any offset composes.
font = {"providers": []}
space_adv = {}
NEG_BASE = 0xF800  # F800..: -1,-2,-4,-8,-16,-32,-64,-128
for i in range(8):
    space_adv[chr(NEG_BASE + i)] = -(1 << i)
space_adv[chr(NEG_BASE + 8)] = 1   # small positive nudge if needed
font["providers"].append({"type": "space", "advances": space_adv})

def glyph(codepoint, texture, ascent, height):
    font["providers"].append({
        "type": "bitmap",
        "file": texture,
        "ascent": ascent,
        "height": height,
        "chars": [chr(codepoint)]})

# machine 9x6 glyph at E000: the texture is 176x222 at gui scale 1x
# font bitmaps render height in font pixels; gui textures need height=222*?
# standard: use height equal to texture pixel height /2? iterate visually.
glyph(0xE000, "slimefun:gui/machine_9x6.png", 13, 222)

with open(OUT + "/assets/slimefun/font/gui.json", "w") as f:
    json.dump(font, f)
print("generated")
