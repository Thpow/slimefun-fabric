"""Chapter splash art + header glyphs (art direction 2.7 continuation).

Fifteen guide chapters (atlas.json order, incl. the Still Path's "stillness")
each get:
  chapter/emblem_<id>.png   10x10 motif glyph in the chapter's discipline accent
  chapter/splash_<id>.png   176x222 transparent window layer: a decorative
                            banner across the title bar's right half — motif
                            silhouette + gradient sweep in discipline colours

Both are bitmap font glyphs composited into the layered chapter window title
(J2 machinery): the splash overlaps the frame/layout/strip layers exactly,
the emblem sits in the text flow before the chapter name.

Motifs are ASCII masks so the vocabulary is reviewable data, not pixel dumps.
"""
import os

from PIL import Image, ImageDraw

from . import palette

WINDOW_W = 176

# 10x10 masks; '#' is the motif body, '+' a highlight pixel
MOTIFS = {
    "workshop": [
        "....###...",
        "...#####..",
        "..####....",
        "..+##.....",
        ".##.......",
        ".#........",
        "####......",
        ".####.....",
        "....##....",
        "..........",
    ],
    "foundry": [
        "..#....#..",
        "..##..##..",
        "...#++#...",
        "....##....",
        "..######..",
        ".########.",
        ".#+####+#.",
        ".########.",
        "..######..",
        "...####...",
    ],
    "power": [
        ".....###..",
        "....###...",
        "...###....",
        "..######..",
        "....###...",
        "...###....",
        "..##......",
        ".##.......",
        ".#........",
        "..........",
    ],
    "industry": [
        "...#..#...",
        "..######..",
        ".##+##+##.",
        ".##....##.",
        "#.#.##.#.#",
        ".##....##.",
        ".##+##+##.",
        "..######..",
        "...#..#...",
        "..........",
    ],
    "logistics": [
        "..........",
        "..#####...",
        ".#.....#..",
        ".#..#..#..",
        ".#######..",
        "..........",
        "..#...#...",
        ".###.###..",
        "..........",
        "##########",
    ],
    "garden": [
        ".....##...",
        "....###+..",
        "...#####..",
        "..####+#..",
        ".####+##..",
        "..#+####..",
        "...####...",
        "....##....",
        "....#.....",
        "..........",
    ],
    "kitchen": [
        "....#.....",
        "...#+#....",
        "....#.....",
        "...###....",
        "..#+#+#...",
        "...###....",
        "..#+#+#...",
        "....#.....",
        "....#.....",
        "..........",
    ],
    "life": [
        "..........",
        ".##...##..",
        "####.####.",
        "#+#######.",
        ".#######..",
        "..#####...",
        "...###....",
        "....#.....",
        "..........",
        "..........",
    ],
    "arcana": [
        "....#.....",
        "....##....",
        "#..#++#..#",
        ".#.####.#.",
        "..######..",
        ".#.####.#.",
        "#..#++#..#",
        "....##....",
        "....#.....",
        "..........",
    ],
    "memory": [
        "..######..",
        ".#......#.",
        ".#.####.#.",
        ".#.#..#.#.",
        ".#.####.#.",
        ".#.#....#.",
        ".#.####.#.",
        ".#......#.",
        "..######..",
        "..........",
    ],
    "arsenal": [
        "........#.",
        ".......##.",
        "......##..",
        "..#..##...",
        ".##.##....",
        "..###.....",
        "...#.#....",
        "..#...#...",
        ".#........",
        "..........",
    ],
    "science": [
        "...####...",
        "....##....",
        "....##....",
        "...####...",
        "..#+###...",
        ".#++####..",
        ".#++####..",
        ".######...",
        "..####....",
        "..........",
    ],
    "orbit": [
        "...####...",
        "..#....#..",
        ".#......#.",
        ".#..##..#.",
        ".#..##..#.",
        ".#......#.",
        "..#....#..",
        "...####.#.",
        "......##..",
        "..........",
    ],
    "horizon": [
        "..........",
        "....##....",
        "...#++#...",
        "..#++++#..",
        "..........",
        "#.#.#..#.#",
        "##########",
        "..........",
        ".#....#...",
        "..........",
    ],
    "stillness": [
        "..........",
        "....##....",
        "...#..#...",
        "..#....#..",
        "...#..#...",
        "....##....",
        "..........",
        "..#.##.#..",
        "..........",
        "..........",
    ],
}

# chapter -> discipline comes from visual.json's chapterDiscipline; the Still
# Path chapter is unmapped there and stays in neutral silver-blue
STILLNESS_ACCENT = "#8FA2B8"


def _hex(color):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))


def emblem(motif, accent_hex):
    """10x10 glyph: motif body in the discipline accent, '+' pixels brightened."""
    img = Image.new("RGBA", (10, 10), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    body = _hex(accent_hex)
    hi = palette.shade(body, 70)
    rows = MOTIFS[motif]
    for y, row in enumerate(rows):
        for x, px in enumerate(row):
            if px == "#":
                d.point((x, y), fill=body)
            elif px == "+":
                d.point((x, y), fill=hi)
    return img


def splash(motif, accent_hex, rows=6):
    """Full-window transparent layer: a quiet banner across the title bar's
    right half — a gradient sweep in discipline colours with the motif drawn
    twice (solid + ghost) as a silhouette. Painted to sit behind the title
    text's right side, clear of the name at the left inset."""
    from . import font as fontmod
    h = fontmod.window_height(rows)
    img = Image.new("RGBA", (WINDOW_W, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    body = _hex(accent_hex)
    # gradient sweep: horizontal streaks fading out leftwards inside the
    # title band (y 3-12), starting behind the right half
    for i in range(10):
        alpha_base = 150 - i * 12
        x0 = 96 + i * 3
        col = palette.shade(body, -20 + i * 6)
        for y in range(3, 13, 2):
            d.line((x0, y, 171, y), fill=col + (max(0, alpha_base),))
    # motif silhouette at the right end, solid and ghost-echoed
    rows_mask = MOTIFS[motif]
    for xoff, alpha in ((160, 255), (152, 110)):
        for y, row in enumerate(rows_mask):
            for x, px in enumerate(row):
                if px in "#+" and 2 + y < h and xoff + x < WINDOW_W:
                    shade = palette.shade(body, 40) if px == "+" else body
                    d.point((xoff + x, 2 + y), fill=shade + (alpha,))
    return img


def load_chapter_order(repo):
    """Chapter ids in atlas order — the splash/emblem glyph allocation follows
    this exactly, so Java and the pack never disagree."""
    import json
    with open(repo + "/src/main/resources/slimefun/horizons/atlas.json") as f:
        atlas = json.load(f)
    return [c["id"] if isinstance(c, dict) else c for c in atlas]


def load_chapter_accents(repo):
    """Chapter id -> accent hex: discipline accent from visual.json where
    mapped, neutral silver-blue otherwise (the Still Path chapter)."""
    import json
    visual_path = repo + "/src/main/resources/slimefun/horizons/visual.json"
    mapping = {}
    if os.path.exists(visual_path):
        with open(visual_path) as f:
            mapping = json.load(f).get("chapterDiscipline", {})
    return mapping


def write_chapter_art(out, chapter_ids, chapter_discipline):
    os.makedirs(out + "/assets/slimefun/textures/gui/chapter", exist_ok=True)
    count = 0
    for cid in chapter_ids:
        discipline = chapter_discipline.get(cid)
        accent = (palette.DISCIPLINES[discipline]["accent"]
                  if discipline in palette.DISCIPLINES else STILLNESS_ACCENT)
        motif = cid if cid in MOTIFS else "memory"
        emblem(motif, accent).save(
            out + "/assets/slimefun/textures/gui/chapter/emblem_%s.png" % cid)
        splash(motif, accent).save(
            out + "/assets/slimefun/textures/gui/chapter/splash_%s.png" % cid)
        count += 2
    return count
