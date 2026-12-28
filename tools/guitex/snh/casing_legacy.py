"""Legacy per-machine casing painters (moved verbatim from generate.py).

Kept for the pre-SNH look and for reference; the Slimetech New Horizons
re-skin uses snh/vendor_casings.py instead."""
import json
from PIL import Image, ImageDraw
from .gui import bevel


def shade(color, amount):
    return tuple(max(0, min(255, int(color[i:i + 2], 16) + amount)) for i in (1, 3, 5))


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


