"""Generates per-machine-family GUI textures + font definitions for the slimefun
merged resource pack. All variants share the exact vanilla 9x6 container pixel
layout (so they feel native) but carry purpose-specific accent colors and
title-bar motifs. Referenced from menu titles via negative-space font glyphs."""
import json, os
from PIL import Image, ImageDraw

OUT = os.path.dirname(os.path.abspath(__file__)) + "/out"
os.makedirs(OUT + "/assets/slimefun/textures/gui", exist_ok=True)
os.makedirs(OUT + "/assets/slimefun/font", exist_ok=True)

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
    img.save(OUT + "/assets/slimefun/textures/gui/%s_9x%d.png" % (kind, rows))

for kind, (accent, panel, tb) in THEMES.items():
    for rows in (6, 3, 1, 2, 4, 5):
        window(kind, accent, panel, tb, rows=rows)

# ---- font json ----
font = {"providers": []}
space_adv = {}
NEG_BASE = 0xF800
for i in range(8):
    space_adv[chr(NEG_BASE + i)] = -(1 << i)
space_adv[chr(NEG_BASE + 8)] = 1
font["providers"].append({"type": "space", "advances": space_adv})

# ---- tiny HUD icons: 8x8 pixel art at 0xE100+ ----
import math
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

icons = {"bolt": icon_bolt(), "rad": icon_rad(), "drop": icon_drop(), "gear": icon_gear()}
for name, img in icons.items():
    img.save(OUT + "/assets/slimefun/textures/gui/icon_%s.png" % name)

# ---- machine block textures (polymer-style noteblock carriers) ----
os.makedirs(OUT + "/assets/slimefun/textures/block", exist_ok=True)
os.makedirs(OUT + "/assets/slimefun/models/block", exist_ok=True)
os.makedirs(OUT + "/assets/minecraft/blockstates", exist_ok=True)

def casing_side(accent):
    img = Image.new("RGBA", (16, 16), (32, 34, 42, 255))
    d = ImageDraw.Draw(img)
    # metal frame border
    d.rectangle([0, 0, 15, 15], outline=(18, 19, 25, 255))
    d.line([1, 1, 14, 1], fill=(70, 74, 88, 255))
    d.line([1, 1, 1, 14], fill=(70, 74, 88, 255))
    # corner rivets
    for (x, y) in [(2, 2), (13, 2), (2, 13), (13, 13)]:
        d.point((x, y), fill=(90, 96, 112, 255))
    # vent slots middle with bevel highlight
    for i in range(3):
        y = 6 + i * 2
        d.line([4, y, 11, y], fill=(12, 13, 17, 255))
        d.line([4, y + 1, 11, y + 1], fill=(48, 52, 64, 255))
    # panel seams
    d.line([3, 2, 3, 13], fill=(24, 26, 33, 255))
    d.line([12, 2, 12, 13], fill=(24, 26, 33, 255))
    # accent strip bottom
    d.line([2, 14, 13, 14], fill=accent)
    return img

def casing_top(accent):
    img = Image.new("RGBA", (16, 16), (40, 42, 52, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=(18, 19, 25, 255))
    d.rectangle([3, 3, 12, 12], outline=(24, 26, 33, 255))
    # accent corner ticks
    for point in ((2, 2), (13, 2), (2, 13), (13, 13)):
        d.point(point, fill=accent)
    return img

# Front-panel pixel motifs: recess (.), shadow (o), steel (s/S),
# accent (a/A), and a contrasting signal light (*).
MACHINE_PANELS = {
    "ARMOR_AUTO_CRAFTER": ("#5282C2", "#A8EEFF",
        "..AssA..", ".AsSSsA.", "AsSSSSsA", "osSssSso",
        ".sSaaSs.", ".sSaaSs.", ".ssssss.", "..oooo.."),
    "AUTO_ANVIL": ("#8397AB", "#FFC271",
        ".SSSa...", ".SssS...", "...Ss...", "....So..",
        "SSSSSSSs", ".ssssso.", "...ss...", "..ssss.."),
    "AUTO_BREWER": ("#9963C9", "#FFC0F2",
        "...SS...", "...ss.*.", "...aa...", "..a..a..",
        ".a..*.a.", ".aA...a.", ".aAAAaa.", "..oooo.."),
    "AUTO_DISENCHANTER": ("#CF588C", "#FF9BBE",
        "a.oSSo.a", "..oSSo..", "...aa...", ".a.AA.a.",
        "..aAAa..", "...**...", ".oS**So.", "a.oooo.a"),
    "AUTO_DRIER": ("#BC784A", "#FFD18A",
        "a..a..a.", ".a..a..a", "a..a..a.", ".a..a..a",
        "........", ".**A*A*.", "SSSSSSSS", ".oooooo."),
    "AUTO_ENCHANTER": ("#955BE1", "#A3FCFF",
        "Aa....aA", "a..**..a", "..*AA*..", ".*AaaA*.",
        "..*AA*..", "a..**..a", "Aa....aA", ".aAAAAa."),
    "BOOK_BINDER": ("#9F704E", "#FFE2A3",
        "........", ".SS..SS.", "S**SS**S", "S*AaaA*S",
        "S**aa**S", "aSSaaSSa", ".ooaa.oo", "....o..."),
    "CARBON_PRESS": ("#607485", "#A6E2F5",
        "SSSSSSSS", "...ss...", "..ssss..", "oo....oo",
        "oo.**.oo", "oo*aa*oo", "ssssssss", "SSSSSSSS"),
    "CHARGING_BENCH": ("#CFA344", "#FFF08B",
        "...**...", "..**....", ".**.....", ".*****..",
        "...**...", "..**....", ".**.....", "SSaSSaSS"),
    "CROP_GROWTH_ACCELERATOR": ("#62A052", "#CFFF83",
        "...A..*.", "..AA....", "..A.aA..", "..AaA...",
        "...A....", "a..A..a.", ".A.A.A..", "SSSSSSSS"),
    "ELECTRIC_DUST_WASHER": ("#368FB9", "#A4ECFF",
        "aAaaaAaa", "AaAAAaAA", "aA*aAa*a", "sAsAsAsA",
        "AsAsAsAs", "s*s*s*s*", "SSSSSSSS", ".o.oo.o."),
    "ELECTRIC_FURNACE": ("#D97437", "#FFCB75",
        ".SSSSSS.", "SssooosS", "soaAAaos", "soAooAos",
        "soaAAaos", "sooAAoos", "so****os", "SSssssSS"),
    "ELECTRIC_GOLD_PAN": ("#B88632", "#FFE689",
        "........", "......aA", ".....AA.", "SSSSSS..",
        "s*As*s..", ".s*Ass..", "..SS....", "...o...."),
    "ELECTRIC_INGOT_FACTORY": ("#BF7746", "#FFBD66",
        ".SSSSSS.", "...Aa...", "..Aaa...", "....A...",
        ".SooooS.", "sS****Ss", ".ssssss.", "SSSSSSSS"),
    "ELECTRIC_INGOT_PULVERIZER": ("#8F9FB1", "#E0F1F9",
        "SSSSSSSS", "...Ss...", "...Ss...", "..SSss..",
        ".SSSSss.", ".o*o**o.", "sS**o*Ss", ".ssssss."),
    "ELECTRIC_ORE_GRINDER": ("#63999D", "#DBEEF3",
        ".S......", "SSS.S...", ".SoSSS..", "SSSsSoS.",
        ".S.sSSS.", "..sSSoSs", "...sSSS.", "....sS.."),
    "ELECTRIC_PRESS": ("#B19D49", "#FFF275",
        "sSSSSSSs", "s..SS..s", "sAAssAAs", "sSSSSSSs",
        "s......s", "so....os", "sSSSSSSs", "a.a.a.a."),
    "ELECTRIC_SMELTERY": ("#E98930", "#FFEA89",
        "sSSSSSSs", "saaaaaas", "saSASaSs", "sAS*SaSs",
        "s*S*SaSs", "s*S*SASs", "s******s", "SSssssSS"),
    "ELECTRIFIED_CRUCIBLE": ("#CA592B", "#FFE06E",
        "..a..a..", ".a..a...", "........", "S*a*A**S",
        "sSA**ASs", ".sSSSSs.", "..ssss..", "...SS..."),
    "ENHANCED_AUTO_CRAFTER": ("#5AAFA8", "#AAFFDF",
        "oaoAAoao", "a.*ss*.a", "o*ssss*o", "AsS**SsA",
        "AsS**SsA", "o*ssss*o", "a.*ss*.a", "oaoAAoao"),
    "FOOD_COMPOSTER": ("#749449", "#DAEA81",
        "SSSSSSSS", "s.A.A..s", "s..AA..s", "s...A..s",
        "saA.AAas", "saAAaaAs", "s*aAaA*s", "SSSSSSSS"),
    "FOOD_FABRICATOR": ("#A19B46", "#FFE38F",
        "a..**..a", "a.*A*..a", "a..*A*.a", "a.*A*..a",
        "a..A*..a", "a..A...a", ".sSSSSs.", "SSssssSS"),
    "FREEZER": ("#429ABC", "#CBF8FF",
        "AAaaaAAA", "A..*...a", "A*.*.*.a", "A.***..a",
        "A*.*.*.a", "A..*...a", "aaaaaaaA", "SS.SS.SS"),
    "GEO_MINER": ("#977958", "#FFCC73",
        "..SSSS..", "..aSSa..", "..SssS..", "...SS...",
        "..sSSs..", "a..ss..a", "As.ss.sA", "saAaaAas"),
    "GPS_TRANSMITTER": ("#528DAB", "#B5FAFF",
        "*..a....", "..a.A...", "a..A.a..", ".A..*SS.",
        "..a.SSs.", "....Ss..", "....ss..", "..ssss.."),
    "HEATED_PRESSURE_CHAMBER": ("#BB674D", "#FFBB72",
        "..SSSS..", ".SaaaaS.", "SaAooaAS", "Sa***AaS",
        "Saa**aaS", "SaaaaaaS", ".SssssS.", "..SSSS.."),
    "IRON_GOLEM_ASSEMBLER": ("#8A997E", "#F6D3A0",
        "....aa..", "..SSSS..", ".SSSSSS.", ".S*SS*S.",
        ".SSssSS.", "..SssS..", ".SssssS.", "SS.aa.SS"),
    "OIL_PUMP": ("#BF9346", "#F9E096",
        "..***...", ".**s**..", "..***...", "...s.aAa",
        "sSSs.AoA", "SooSaAoa", "SooSaa..", "A.A.A.A."),
    "PRODUCE_COLLECTOR": ("#72994B", "#F4BD72",
        "....A...", "...A..A.", ".***.AA.", ".*A*AA..",
        "SSSSSSSS", ".asasas.", ".asasas.", "..sass.."),
    "REFINERY": ("#558B94", "#A7FFDE",
        ".SS..ss.", ".sSssSs.", ".sA..Sa.", ".sA..S*.",
        ".sA..S*.", ".sAaaS*.", ".ssssss.", "ASSSSSSA"),
    "VANILLA_AUTO_CRAFTER": ("#AB8052", "#FFDB9E",
        "sSSSSSSs", "Sa.A.aAS", "S.......", "Sa.S.aAS",
        "S.......", "Sa.a.AaS", "sSSSSSSs", ".s....s."),
    "WITHER_ASSEMBLER": ("#785DA1", "#EFBAFF",
        "..SSSS..", "s.S**S.s", "SSSssSSS", "s..SS..s",
        "..sSSs..", ".s.SS.s.", "s..ss..s", "...aa..."),
    "BIO_REACTOR": ("#559853", "#C1FF65",
        "sSSSSSSs", "s..AA..s", "s.A*A..s", "sA*A.a.s",
        "saA.aA.s", "s.aAAaas", "saaaaaas", "SSssssSS"),
    "COAL_GENERATOR": ("#968B7D", "#FFAB58",
        "a...a...", "SssSSssS", "SooosooS", "SoosoosS",
        "SossossS", "S*a*aa*S", "sSSSSSSs", ".s.ss.s."),
    "COMBUSTION_REACTOR": ("#C27040", "#FFE58B",
        "SSSSSSSS", ".a.**.a.", "a.****.a", ".**AA**.",
        "a**AA**a", ".A****A.", ".sSSSSs.", "a.a.a.a."),
    "LAVA_GENERATOR": ("#BF4F32", "#FFD060",
        "SSSSSSSS", "s*....*s", "s**..**s", "sa**a*as",
        "sa****as", "s*a**a*s", "saaaaaas", "SSSSSSSS"),
    "MAGNESIUM_GENERATOR": ("#648BAE", "#EEFDFF",
        "sSSSSSSs", "s..**..s", "s.*AA*.s", "s*AAAA*s",
        "s**AA**s", "s**aa**s", "s.A**A.s", "SSssssSS"),
    "NETHERSTAR_REACTOR": ("#976DC5", "#FFF3CA",
        "a..**..a", "..a**a..", ".a.**.a.", "********",
        "***AA***", ".a.**.a.", "..a**a..", "a..**..a"),
    "NUCLEAR_REACTOR": ("#828939", "#F3FF83",
        "sSSSSSSs", "s*....*s", "s**..**s", "s..**..s",
        "s..**..s", "s..**..s", "s.****.s", "SSssssSS"),
    "SOLAR_GENERATOR": ("#348CB1", "#93EAFF",
        "aaaaaaaa", "aAAaAAAa", "a**a**Aa", "aaaaaaaa",
        "aAAaAA*a", "a*Aa*AAa", "aaaaaaaa", ".SssssS."),
}

CAPACITOR_IDS = (
    "SMALL_CAPACITOR", "MEDIUM_CAPACITOR", "BIG_CAPACITOR", "LARGE_CAPACITOR",
    "CARBONADO_EDGED_CAPACITOR", "ENERGIZED_CAPACITOR",
)
CAPACITOR_COLORS = ("#82AA55", "#79BE45", "#D5BB50", "#E59445", "#B979DB", "#56D4CA")
SOLAR_COLORS = ("#348CB1", "#359DB9", "#47B0C8", "#61C6DF")


def paint_pixels(d, origin, rows, palette):
    ox, oy = origin
    for y, row in enumerate(rows):
        for x, pixel in enumerate(row):
            if pixel in palette:
                d.point((ox + x, oy + y), fill=palette[pixel])


def casing_front(accent, signal, rows, tier):
    img = casing_side(accent)
    d = ImageDraw.Draw(img)
    bevel(d, (3, 2, 12, 11), "#171D28", "#0D1118", "#515D6B")
    paint_pixels(d, (4, 3), rows, {
        "o": "#303947", "s": "#77889A", "S": "#B2C1CE",
        "a": shade(accent, -28), "A": shade(accent, 25), "*": signal,
    })
    for pip in range(tier):
        x = 2 + pip * 2
        d.point((x, 12), fill=shade(accent, 64))
        d.point((x, 13), fill=shade(accent, -8))
    return img


def machine_casing(mid):
    family, sep, suffix = mid.rpartition("_")
    kind, tier = (family, int(suffix)) if sep and suffix.isdigit() else (mid, 1)
    if mid in CAPACITOR_IDS:
        tier = CAPACITOR_IDS.index(mid) + 1
        accent = CAPACITOR_COLORS[tier - 1]
        signal = shade(accent, 75)
        rows = ("..SSSS..",) + ("..soos..",) * (6 - tier) + ("..s**s..",) * tier + ("..SSSS..",)
    else:
        accent, signal, *rows = MACHINE_PANELS[kind]
        if kind == "SOLAR_GENERATOR":
            accent = SOLAR_COLORS[tier - 1]
    top = casing_top(accent)
    d = ImageDraw.Draw(top)
    if kind == "SOLAR_GENERATOR":
        bevel(d, (3, 3, 12, 12), "#17365A", "#53809A", "#101C35")
        for y in (5, 8, 11):
            for x in (5, 8, 11):
                d.rectangle((x - 1, y - 1, x, y), fill=shade(accent, -24))
                d.point((x - 1, y - 1), fill=shade(accent, 24))
    else:
        for x in (5, 10):
            d.line((x, 4, x, 11), fill=shade(accent, -68))
            d.point((x, 4), fill=shade(accent, -12))
    return casing_front(accent, signal, rows, tier), casing_side(accent), top


REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
with open(REPO + "/src/main/resources/slimefun/electric.json") as f:
    electric = json.load(f)
with open(REPO + "/src/main/resources/slimefun/items.json") as f:
    items = json.load(f)
items_map = items.get("items", items)

INSTRUMENTS = ["harp","basedrum","snare","hat","bass","flute","bell","guitar",
               "chime","xylophone","iron_xylophone","cow_bell","didgeridoo","bit",
               "banjo","pling"]
machine_ids = sorted({
    mid for section in ("machineConfig", "generators", "capacitors")
    for mid in electric.get(section, {}) if items_map.get(mid, {}).get("base") == "NOTE_BLOCK"
})

carrier_map = {}
for idx, mid in enumerate(machine_ids):
    inst = INSTRUMENTS[idx % len(INSTRUMENTS)]
    note = 1 + idx // len(INSTRUMENTS)
    carrier_map[mid] = [inst, note]
    sfid = mid.lower()
    front, side, top = machine_casing(mid)
    for face, image in (("front", front), ("side", side), ("top", top)):
        image.save(f"{OUT}/assets/slimefun/textures/block/{sfid}_{face}.png")
    model = {
        "parent": "minecraft:block/cube",
        "textures": {
            "particle": "slimefun:block/%s_front" % sfid,
            "north": "slimefun:block/%s_front" % sfid,
            "south": "slimefun:block/%s_side" % sfid,
            "east": "slimefun:block/%s_side" % sfid,
            "west": "slimefun:block/%s_side" % sfid,
            "up": "slimefun:block/%s_top" % sfid,
            "down": "slimefun:block/%s_side" % sfid,
        },
    }
    with open(OUT + "/assets/slimefun/models/block/%s.json" % sfid, "w") as f:
        json.dump(model, f)

# carrier map artifact for the java side + items.json flip list
with open(REPO + "/tools/guitex/out/carrier_map.json", "w") as f:
    json.dump(carrier_map, f, indent=1)
print("carriers:", len(carrier_map), "machines")

# Override only carrier states; all other states use the underlying vanilla pack.
nb = {"variants": {}}
for mid, (inst, note) in carrier_map.items():
    key = "instrument=%s,note=%d,powered=false" % (inst, note)
    nb["variants"][key] = {"model": "slimefun:block/%s" % mid.lower()}
with open(OUT + "/assets/minecraft/blockstates/note_block.json", "w") as f:
    json.dump(nb, f)

def filled_flask():
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.polygon([(6, 4), (9, 4), (9, 7), (12, 9), (12, 12), (10, 14),
               (5, 14), (3, 12), (3, 9), (6, 7)], fill="#376974", outline="#172B34")
    d.polygon([(4, 10), (6, 9), (8, 10), (11, 9), (11, 12), (10, 13),
               (5, 13), (4, 12)], fill="#3CA951")
    d.line((4, 10, 6, 9, 8, 10, 11, 9), fill="#BCFA69")
    d.line((4, 9, 6, 7, 6, 5), fill="#C2FFF0")
    d.rectangle((6, 2, 9, 4), fill="#98552D", outline="#54332B")
    d.line((6, 2, 9, 2), fill="#DF9F59")
    d.point((7, 12), fill="#C1FF64")
    for x, y in ((3, 5), (12, 6), (13, 11)):
        d.line((x - 1, y, x + 1, y), fill="#80EAA3")
        d.line((x, y - 1, x, y + 1), fill="#80EAA3")
        d.point((x, y), fill="#E5FFB0")
    return img


def debug_fish():
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.polygon([(1, 4), (5, 6), (7, 5), (8, 3), (11, 4), (13, 5), (15, 7),
               (15, 9), (12, 11), (9, 11), (8, 13), (6, 11), (5, 10), (1, 12), (2, 8)],
              fill="#339FAC", outline="#132C48")
    d.line((5, 7, 7, 6, 10, 6, 12, 5), fill="#9FF9EE")
    d.line((5, 9, 7, 10, 11, 10, 13, 9), fill="#28738F")
    d.line((2, 5, 4, 7, 3, 8, 2, 11), fill="#F1AD56")
    d.line((6, 8, 8, 8, 8, 7, 10, 7), fill="#D4BD67")
    d.point((6, 8), fill="#FFEB94")
    d.point((9, 4), fill="#FFCB60")
    d.line((11, 7, 13, 7), fill="#FFD36C")
    d.line((12, 6, 12, 8), fill="#FFEBA0")
    d.point((12, 7), fill="#172238")
    return img


def smart_port():
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.polygon([(4, 1), (11, 1), (14, 4), (14, 12), (11, 14), (4, 14),
               (1, 12), (1, 4)], fill="#465869", outline="#151F2A")
    d.line((2, 5, 2, 4, 4, 2, 11, 2, 13, 4), fill="#B0C4CA")
    bevel(d, (3, 4, 12, 10), "#20323A", "#17252D", "#80919A")
    d.polygon([(5, 6), (8, 6), (8, 5), (10, 7), (8, 9), (8, 8), (5, 8)],
              fill="#86E7AD")
    d.line((4, 12, 11, 12), fill="#1E2A35")
    d.point((5, 12), fill="#97FA81")
    d.point((10, 12), fill="#FFD183")
    d.point((3, 11), fill="#97AAB1")
    d.point((12, 11), fill="#97AAB1")
    return img


def reinforced_cast(shape):
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.polygon([(3, 1), (12, 1), (14, 3), (14, 12), (12, 14), (3, 14),
               (1, 12), (1, 3)], fill="#362B49", outline="#171324")
    d.line((2, 11, 2, 4, 4, 2, 11, 2), fill="#7D65A2")
    d.line((4, 13, 11, 13, 13, 11, 13, 4), fill="#221A36")
    for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
        d.point((x, y), fill="#B892E8")
    d.polygon(shape, fill="#171126", outline="#9A68CF")
    return img


item_sprites = {
    "slimefun:item/filled_flask_of_knowledge": filled_flask(),
    "slimefun:item/debug_fish": debug_fish(),
    "slimefun:item/crafter_smart_port": smart_port(),
    "slimetinker:item/nugget_cast_reinforced_draconium": reinforced_cast(
        [(7, 5), (9, 6), (10, 8), (8, 10), (5, 9), (5, 7)]),
    "slimetinker:item/ingot_cast_reinforced_draconium": reinforced_cast(
        [(6, 5), (11, 5), (12, 7), (9, 10), (4, 10), (3, 8)]),
    "slimetinker:item/block_cast_reinforced_draconium": reinforced_cast(
        [(7, 3), (11, 5), (11, 10), (7, 12), (4, 10), (4, 5)]),
}
for item_model, sprite in item_sprites.items():
    namespace, path = item_model.split(":")
    texture_file = f"{OUT}/assets/{namespace}/textures/{path}.png"
    model_file = f"{OUT}/assets/{namespace}/models/{path}.json"
    for file in (texture_file, model_file):
        os.makedirs(os.path.dirname(file), exist_ok=True)
    sprite.save(texture_file)
    with open(model_file, "w") as f:
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": item_model}}, f)

kinds = list(THEMES.keys())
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

with open(OUT + "/assets/slimefun/font/gui.json", "w") as f:
    json.dump(font, f)
print("generated %d variants: %s" % (len(kinds), ",".join(kinds)))
print("glyph order:", {k: hex(0xE000 + i) for i, k in enumerate(kinds)})
