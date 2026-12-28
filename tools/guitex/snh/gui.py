"""GUI window textures and tiny HUD icons (moved verbatim from the legacy
generate.py). All variants share the exact vanilla 9x6 container pixel layout
but carry purpose-specific accent colors and title-bar motifs."""
from PIL import Image, ImageDraw

# machine family -> (metallic accent, steel faceplate, recessed nameplate)
THEMES = {
    "machine":    ("#60B2BB", "#A6AEBA", "#1B1F28"),
    "furnace":    ("#D7975C", "#B1ACA8", "#261E18"),
    "industrial": ("#72AD99", "#A3AFAD", "#1C2524"),
    "crafter":    ("#779ED3", "#A3ADBD", "#1B1F28"),
    "energy":     ("#D4AD5B", "#B2AFA6", "#262119"),
    "magic":      ("#A58CC8", "#AEA9BA", "#231E28"),
    "guide":      ("#83B6C2", "#A8B1B9", "#1B1F28"),
}


def shade(color, amount):
    return tuple(max(0, min(255, int(color[i:i + 2], 16) + amount)) for i in (1, 3, 5))


def bevel(d, box, fill, top_left, bottom_right):
    x0, y0, x1, y1 = box
    d.rectangle(box, fill=fill)
    d.line((x0, y1, x0, y0, x1, y0), fill=top_left)
    d.line((x0 + 1, y1, x1, y1, x1, y0 + 1), fill=bottom_right)


def slot(d, x, y, fill, shadow, highlight, size=18):
    bevel(d, (x, y, x + size - 1, y + size - 1), fill, shadow, highlight)


def flow_arrow(d, x, y, accent):
    d.polygon([(x, y + 3), (x + 6, y + 3), (x + 6, y),
               (x + 13, y + 6), (x + 6, y + 12), (x + 6, y + 9),
               (x, y + 9)], fill=accent, outline="#34383F")
    d.line((x + 1, y + 4, x + 7, y + 4, x + 7, y + 2, x + 11, y + 6),
           fill=shade(accent, 44))
    d.line((x + 1, y + 8, x + 7, y + 8, x + 7, y + 10, x + 11, y + 7),
           fill=shade(accent, -38))


def motif(d, kind, accent, w):
    """small pixel motif in the right end of the title bar"""
    x0 = w - 14
    a = accent
    if kind == "furnace":  # flame
        for (dx, dy) in [(3, 2), (2, 3), (3, 3), (4, 3), (2, 4), (3, 4), (4, 4),
                          (1, 5), (2, 5), (3, 5), (4, 5), (5, 5), (2, 6), (3, 6), (4, 6), (3, 7)]:
            d.point((x0 + dx, 3 + dy), fill=a)
    elif kind == "industrial":  # gear teeth cross
        for (dx, dy) in [(1, 1), (3, 0), (5, 1), (0, 3), (6, 3), (1, 5), (3, 6), (5, 5),
                          (2, 2), (4, 2), (2, 4), (4, 4)]:
            d.point((x0 + dx, 3 + dy), fill=a)
    elif kind == "crafter":  # wrench-ish diagonal
        for i in range(6):
            d.point((x0 + 1 + i, 4 + i), fill=a)
            d.point((x0 + 2 + i, 4 + i), fill=a)
        d.point((x0 + 1, 4), fill=a)
        d.point((x0 + 6, 10), fill=a)
    elif kind == "energy":  # lightning bolt
        for (dx, dy) in [(4, 1), (3, 2), (4, 2), (2, 3), (3, 3), (5, 3), (2, 4), (4, 4),
                          (1, 5), (3, 5), (2, 6), (1, 7), (2, 7)]:
            d.point((x0 + dx, 2 + dy), fill=a)
    elif kind == "magic":  # sparkle diamond
        for (dx, dy) in [(3, 0), (3, 1), (1, 3), (2, 3), (3, 3), (4, 3), (5, 3),
                          (3, 5), (3, 6), (2, 2), (4, 2), (2, 4), (4, 4)]:
            d.point((x0 + dx, 3 + dy), fill=a)
    elif kind == "guide":  # terminal prompt >_
        for (dx, dy) in [(0, 1), (1, 2), (2, 3), (1, 4), (0, 5), (3, 5), (4, 5), (5, 5)]:
            d.point((x0 + dx + 1, 3 + dy), fill=a)
    else:  # machine: power dot ring
        for (dx, dy) in [(2, 0), (3, 0), (1, 1), (4, 1), (1, 3), (4, 3), (2, 4), (3, 4), (2, 2)]:
            d.point((x0 + dx + 1, 3 + dy), fill=a)


def window(kind, accent, panel, titlebar, rows=6):
    shift = (6 - rows) * 18
    w, h = 176, 222 - shift
    img = Image.new("RGBA", (w, h))
    d = ImageDraw.Draw(img)
    bevel(d, (0, 0, w - 1, h - 1), "#555E69", "#E6EDF1", "#2B3038")
    bevel(d, (1, 1, w - 2, h - 2), "#8E98A3", "#C9D2D9", "#535B64")

    bevel(d, (3, 2, w - 4, 14), titlebar, "#424953", "#59636E")
    d.line((4, 13, w - 5, 13), fill=shade(accent, 38))
    d.line((4, 14, w - 5, 14), fill=accent)
    motif(d, kind, accent, w)

    for y in range(16, 126 - shift):
        d.line((4, y, w - 5, y), fill=shade(panel, (0, 3, -3, 1, -1)[y % 5]))
        x = 6 + (y * 47) % 134
        d.line((x, y, x + 9 + y % 16, y), fill=shade(panel, 5 if y % 2 else -5))

    machine = kind != "guide" and rows == 6
    for row in range(rows):
        for col in range(9):
            x, y = 7 + col * 18, 17 + row * 18
            if machine:
                slot(d, x + 1, y + 1, shade(panel, -7), shade(panel, -17),
                     shade(panel, 9), size=16)
            else:
                slot(d, x, y, "#8B8B8B", "#373737", "#FFFFFF")

    if machine:
        for x in (7, 79):
            bevel(d, (x, 17, x + 17, 34), "#7F8995", "#D6DDE3", "#626D79")
            slot(d, x + 1, 18, "#8C96A1", "#55616D", "#AEB8C0", size=16)

        bevel(d, (24, 52, 60, 70), "#3B82C4", "#7CC0FF", "#1D3E63")
        for x in (25, 43):
            slot(d, x + 1, 54, "#4A5262", "#1D3E63", "#3B82C4", size=16)
        d.line((39, 52, 45, 52), fill="#1D3E63")
        d.line((40, 53, 44, 53), fill="#1D3E63")
        d.point((42, 54), fill="#7CC0FF")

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
        d.point((64, 74), fill="#85CCD9")
        d.point((75, 85), fill="#85CCD9")

        bevel(d, (6, 107, 169, 125), "#454E58", "#292F37", "#737E89")
        for col in range(9):
            slot(d, 8 + col * 18, 108, "#363E48", "#262C34", "#505A65", size=16)
        for x in (7, 168):
            d.line((x, 111, x, 121), fill=shade(accent, -22))

    bevel(d, (3, 126 - shift, w - 4, h - 4), "#C4C7CC", "#E0E3E8", "#777F89")
    for y in (139 - shift, 157 - shift, 175 - shift, 197 - shift):
        for col in range(9):
            slot(d, 7 + col * 18, y, "#8B8B8B", "#373737", "#FFFFFF")

    for x in (3, w - 5):
        for y in (16, h - 7):
            d.rectangle((x, y, x + 1, y + 1), fill="#747E89")
            d.point((x, y), fill="#DFE6EB")
    for x, dx in ((0, 1), (w - 1, -1)):
        for y, dy in ((0, 1), (h - 1, -1)):
            d.point([(x, y), (x + dx, y), (x, y + dy)], fill=(0, 0, 0, 0))
    return img


def write_windows(out):
    for kind, (accent, panel, tb) in THEMES.items():
        for rows in (6, 3, 1, 2, 4, 5):
            img = window(kind, accent, panel, tb, rows=rows)
            img.save(out + "/assets/slimefun/textures/gui/%s_9x%d.png" % (kind, rows))


# ---- tiny HUD icons: 8x8 pixel art ----
def icon_bolt():
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = (255, 210, 60, 255)
    for (x, y) in [(4,0),(3,1),(4,1),(2,2),(3,2),(5,2),(2,3),(4,3),(1,4),(3,4),(2,5),(1,6),(2,6),(1,7)]:
        d.point((x, y), fill=c)
    return img


def icon_rad():
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = (120, 255, 80, 255)
    for (x, y) in [(3,0),(4,0),(3,1),(4,1),(1,2),(6,2),(0,3),(2,3),(5,3),(7,3),(0,4),(7,4),(1,5),(6,5),(2,6),(5,6),(3,3),(4,3),(3,4),(4,4)]:
        d.point((x, y), fill=c)
    return img


def icon_drop():
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = (80, 170, 255, 255)
    for (x, y) in [(3,0),(4,0),(3,1),(4,1),(2,2),(3,2),(4,2),(5,2),(2,3),(3,3),(4,3),(5,3),(1,4),(2,4),(3,4),(4,4),(5,4),(6,4),(1,5),(6,5),(2,6),(5,6),(3,7),(4,7)]:
        d.point((x, y), fill=c)
    return img


def icon_gear():
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = (0, 200, 220, 255)
    for (x, y) in [(3,0),(4,0),(1,1),(6,1),(0,3),(7,3),(2,2),(5,2),(2,5),(5,5),(0,4),(7,4),(1,6),(6,6),(3,7),(4,7),(3,3),(4,3),(3,4),(4,4)]:
        d.point((x, y), fill=c)
    return img


def write_icons(out):
    icons = {"bolt": icon_bolt(), "rad": icon_rad(), "drop": icon_drop(), "gear": icon_gear()}
    for name, img in icons.items():
        img.save(out + "/assets/slimefun/textures/gui/icon_%s.png" % name)
    return icons
