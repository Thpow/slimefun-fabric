"""Font definition builder for slimefun:gui — declared glyph table, overlap-checked.

Glyph allocation (art direction section 4.7):
  U+E000-E0FF  legacy opaque layout windows (unchanged — old titles keep working)
  U+E100-E10F  icons (bolt, rad, drop, gear)
  U+E120-E12B  tier pips T0-T11
  U+E130-E133  state lamps (run, idle, fault, locked)
  U+E140-E19F  layout layers (transparent wells): rowsVariant(6) x family(10)
  U+E200-E25F  frames: rowsVariant(6) x tier(12)
  U+E300-E309  accent strips (10 disciplines)
  U+E400-E410  progress widget, 17 states
  U+E420-E430  energy widget, 17 states
  U+E440-E450  tank widget, 17 states
  U+E460-E468  heat widget, 9 states
  U+F800-F8FF  spacers

Writes font/gui.json, out/glyphs.json (manifest) and Glyphs.java so the Java
side composes layered titles with the same allocation.
"""
import json
import os

ROWS_VARIANTS = (6, 3, 1, 2, 4, 5)
ROWS_BASES = {6: 0xE000, 3: 0xE020, 1: 0xE040, 2: 0xE060, 4: 0xE080, 5: 0xE0A0}

DISCIPLINE_ORDER = ["forge", "grid", "works", "route", "verdant",
                    "arcana", "matter", "arms", "aether", "dawn"]
LAMP_ORDER = ["run", "idle", "fault", "locked"]

LAYER_BASE = 0xE140   # + rowsVariantIndex * 10 + familyIndex
FRAME_BASE = 0xE200   # + rowsVariantIndex * 16 + tier
STRIP_BASE = 0xE300   # + disciplineIndex
PIP_BASE = 0xE120     # + tier
LAMP_BASE = 0xE130    # + lampIndex
ICON_BASE = 0xE100
PROGRESS_BASE = 0xE400
ENERGY_BASE = 0xE420
TANK_BASE = 0xE440
HEAT_BASE = 0xE460
EMBLEM_BASE = 0xE500   # + chapter index (atlas order), 15 chapters
SPLASH_BASE = 0xE510   # + chapter index
DIGIT_BASE = 0xE480    # countdown digits 0-9 + colon (genesis ceremony)


def window_height(rows):
    return 222 - (6 - rows) * 18


def build_font(kinds, icons, pips=None, families=None, chapters=None):
    font = {"providers": []}
    claimed = {}

    def bitmap(file, ascent, height, codepoint, label):
        if codepoint in claimed:
            raise SystemExit("glyph overlap at U+%04X: %s vs %s"
                             % (codepoint, label, claimed[codepoint]))
        claimed[codepoint] = label
        font["providers"].append({
            "type": "bitmap", "file": file, "ascent": ascent, "height": height,
            "chars": [chr(codepoint)]})

    space_adv = {}
    for i in range(8):
        space_adv[chr(0xF800 + i)] = -(1 << i)
    space_adv[chr(0xF808)] = 1
    font["providers"].append({"type": "space", "advances": space_adv})

    # legacy opaque windows
    for idx, kind in enumerate(kinds):
        for rows in ROWS_VARIANTS:
            bitmap("slimefun:gui/%s_9x%d.png" % (kind, rows), 13, window_height(rows),
                   ROWS_BASES[rows] + idx, "legacy window %s 9x%d" % (kind, rows))

    for i, name in enumerate(icons):
        bitmap("slimefun:gui/icon_%s.png" % name, 8, 8, ICON_BASE + i, "icon " + name)

    if pips:
        for tier in range(12):
            bitmap("slimefun:gui/pip_t%d.png" % tier, 3, 3, PIP_BASE + tier,
                   "pip t%d" % tier)

    # layered GUI glyphs
    if families:
        for fidx, family in enumerate(families):
            for ridx, rows in enumerate(ROWS_VARIANTS):
                bitmap("slimefun:gui/layout_%s_9x%d.png" % (family, rows),
                       13, window_height(rows), LAYER_BASE + ridx * 10 + fidx,
                       "layout %s 9x%d" % (family, rows))
        for tier in range(12):
            for ridx, rows in enumerate(ROWS_VARIANTS):
                bitmap("slimefun:gui/frame_t%d_9x%d.png" % (tier, rows),
                       13, window_height(rows), FRAME_BASE + ridx * 16 + tier,
                       "frame t%d 9x%d" % (tier, rows))
        for didx, discipline in enumerate(DISCIPLINE_ORDER):
            bitmap("slimefun:gui/accent_%s.png" % discipline, 13, 16,
                   STRIP_BASE + didx, "accent " + discipline)
        for state in range(17):
            bitmap("slimefun:gui/widget/progress_%02d.png" % state, 10, 12,
                   PROGRESS_BASE + state, "progress %d" % state)
            bitmap("slimefun:gui/widget/energy_%02d.png" % state, 10, 12,
                   ENERGY_BASE + state, "energy %d" % state)
            bitmap("slimefun:gui/widget/tank_%02d.png" % state, 10, 12,
                   TANK_BASE + state, "tank %d" % state)
        for state in range(9):
            bitmap("slimefun:gui/widget/heat_%d.png" % state, 10, 12,
                   HEAT_BASE + state, "heat %d" % state)
        for lidx, lamp in enumerate(LAMP_ORDER):
            bitmap("slimefun:gui/lamp_%s.png" % lamp, 8, 8, LAMP_BASE + lidx, "lamp " + lamp)
    for didx in range(11):
        name = "colon" if didx == 10 else str(didx)
        bitmap("slimefun:gui/digit/%s.png" % name, 8, 8,
               DIGIT_BASE + didx, "countdown digit " + name)
    if chapters:
        for cidx, cid in enumerate(chapters):
            bitmap("slimefun:gui/chapter/emblem_%s.png" % cid, 8, 10,
                   EMBLEM_BASE + cidx, "chapter emblem " + cid)
            # splash layers compose over the frame exactly like layout strips:
            # full-window bitmaps, same ascent/height as the frame glyphs
            bitmap("slimefun:gui/chapter/splash_%s.png" % cid, 13, window_height(6),
                   SPLASH_BASE + cidx, "chapter splash " + cid)
    return font


def write_font(out, font):
    os.makedirs(out + "/assets/slimefun/font", exist_ok=True)
    with open(out + "/assets/slimefun/font/gui.json", "w") as f:
        json.dump(font, f)


def write_manifest(out):
    manifest = {
        "rowsVariants": list(ROWS_VARIANTS),
        "disciplineOrder": DISCIPLINE_ORDER,
        "lampOrder": LAMP_ORDER,
        "layerBase": LAYER_BASE, "frameBase": FRAME_BASE, "stripBase": STRIP_BASE,
        "pipBase": PIP_BASE, "lampBase": LAMP_BASE, "iconBase": ICON_BASE,
        "progressBase": PROGRESS_BASE, "energyBase": ENERGY_BASE,
        "tankBase": TANK_BASE, "heatBase": HEAT_BASE,
        "emblemBase": EMBLEM_BASE, "splashBase": SPLASH_BASE,
        "digitBase": DIGIT_BASE,
    }
    with open(out + "/glyphs.json", "w") as f:
        json.dump(manifest, f, indent=1)
    return manifest


GLYPHS_JAVA = """package com.slimefun.fabric;

/** GENERATED by tools/guitex/snh/font.py — do not edit. Glyph allocation for
 *  the slimefun:gui bitmap font (art direction 4.7). The layered window title
 *  composes frame + layout + accent-strip glyphs over each other with
 *  negative-space advances. */
public final class Glyphs {
    private Glyphs() {}

    public static final int[] ROWS_VARIANTS = {6, 3, 1, 2, 4, 5};
    public static final String[] DISCIPLINES = {"forge", "grid", "works", "route",
            "verdant", "arcana", "matter", "arms", "aether", "dawn"};
    public static final String[] FAMILIES = {"machine", "furnace", "industrial",
            "crafter", "energy", "magic", "guide", "atlas", "blueprint", "assembly"};

    public static final int LAYER_BASE = 0xE140;
    public static final int FRAME_BASE = 0xE200;
    public static final int STRIP_BASE = 0xE300;
    public static final int PIP_BASE = 0xE120;
    public static final int LAMP_BASE = 0xE130;
    public static final int PROGRESS_BASE = 0xE400;
    public static final int ENERGY_BASE = 0xE420;
    public static final int TANK_BASE = 0xE440;
    public static final int HEAT_BASE = 0xE460;
    public static final int EMBLEM_BASE = 0xE500;
    public static final int SPLASH_BASE = 0xE510;
    public static final int DIGIT_BASE = 0xE480;

    /** Chapter ids in atlas order — emblem/splash glyph indices follow this. */
    public static final String[] CHAPTERS = {"workshop", "foundry", "power", "industry",
            "logistics", "garden", "kitchen", "life", "arcana", "memory", "arsenal",
            "science", "orbit", "horizon", "stillness"};

    public static char chapterEmblem(String chapterId) {
        return (char) (EMBLEM_BASE + chapterIndex(chapterId));
    }

    public static char chapterSplash(String chapterId) {
        return (char) (SPLASH_BASE + chapterIndex(chapterId));
    }

    private static int chapterIndex(String chapterId) {
        for (int i = 0; i < CHAPTERS.length; i++) {
            if (CHAPTERS[i].equals(chapterId)) {
                return i;
            }
        }
        return 0;
    }

    /** Countdown digit/colon glyph for one ASCII char, or NUL when unmappable. */
    public static char countdownDigit(char c) {
        if (c >= '0' && c <= '9') {
            return (char) (DIGIT_BASE + (c - '0'));
        }
        return c == ':' ? (char) (DIGIT_BASE + 10) : '\0';
    }

    private static int rowsIndex(int rows) {
        for (int i = 0; i < ROWS_VARIANTS.length; i++) {
            if (ROWS_VARIANTS[i] == rows) {
                return i;
            }
        }
        return 0;
    }

    private static int familyIndex(String family) {
        for (int i = 0; i < FAMILIES.length; i++) {
            if (FAMILIES[i].equals(family)) {
                return i;
            }
        }
        return 0;
    }

    private static int disciplineIndex(String discipline) {
        for (int i = 0; i < DISCIPLINES.length; i++) {
            if (DISCIPLINES[i].equals(discipline)) {
                return i;
            }
        }
        return -1;
    }

    public static char frame(int tier, int rows) {
        return (char) (FRAME_BASE + rowsIndex(rows) * 16 + Math.max(0, Math.min(11, tier)));
    }

    public static char layout(String family, int rows) {
        return (char) (LAYER_BASE + rowsIndex(rows) * 10 + familyIndex(family));
    }

    /** Accent strip glyph for a discipline, or NUL when the discipline is
     *  unknown/neutral — callers skip NUL glyphs so neutral chrome stays bare. */
    public static char strip(String discipline) {
        int idx = disciplineIndex(discipline);
        return idx < 0 ? '\\0' : (char) (STRIP_BASE + idx);
    }

    public static char pip(int tier) {
        return (char) (PIP_BASE + Math.max(0, Math.min(11, tier)));
    }

    public static char lamp(String kind) {
        return switch (kind) {
            case "run" -> (char) LAMP_BASE;
            case "idle" -> (char) (LAMP_BASE + 1);
            case "fault" -> (char) (LAMP_BASE + 2);
            default -> (char) (LAMP_BASE + 3);
        };
    }

    public static char progress(int state) {
        return (char) (PROGRESS_BASE + Math.max(0, Math.min(16, state)));
    }

    public static char energy(int state) {
        return (char) (ENERGY_BASE + Math.max(0, Math.min(16, state)));
    }

    public static char tank(int state) {
        return (char) (TANK_BASE + Math.max(0, Math.min(16, state)));
    }

    public static char heat(int state) {
        return (char) (HEAT_BASE + Math.max(0, Math.min(8, state)));
    }
}
"""


def write_glyphs_java(repo):
    path = repo + "/src/main/java/com/slimefun/fabric/Glyphs.java"
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(GLYPHS_JAVA)
    return path
