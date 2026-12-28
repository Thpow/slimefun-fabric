"""Slimetech New Horizons palette: tier ladder and discipline accents.

Single source of truth for the visual language. Exported as JSON for the Java
side (horizons/palette.json). Tier names/count follow the progression-spine
document: 10 ages to Infinity plus 7 tiers beyond, compressed onto the 12-step
art ladder (see visual.json for the mapping).
"""


def shade(color, amount):
    if isinstance(color, str):
        color = tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))
    return tuple(max(0, min(255, v + amount)) for v in color)


def hexcolor(rgb):
    return "#%02X%02X%02X" % tuple(rgb)


# Tier ladder: body / frame / rivet-glow per tier. T0-T5 are the six existing
# GuideIndex ages; T6-T11 the post-Infinity art ladder. Names follow the
# progression spine (10 ages to Infinity + 7 tiers beyond) mapped onto the 12
# art steps by visual.json's ageTier/ladderTier tables.
TIERS = [
    {"tier": 0,  "name": "First fire",     "body": "#6B5238", "frame": "#3B2C1E", "glow": "#A58A63"},
    {"tier": 1,  "name": "Alloys & runes", "body": "#8A6238", "frame": "#4A3220", "glow": "#D9A865"},
    {"tier": 2,  "name": "Current",        "body": "#565D69", "frame": "#2A2E37", "glow": "#9AA5B2"},
    {"tier": 3,  "name": "Factory floor",  "body": "#3F4651", "frame": "#1D2027", "glow": "#7C8896"},
    {"tier": 4,  "name": "Deep space",     "body": "#C9D2DB", "frame": "#6D7783", "glow": "#FFFFFF"},
    {"tier": 5,  "name": "Infinity",       "body": "#20222A", "frame": "#0C0D12", "glow": "#7FF2E4"},
    {"tier": 6,  "name": "Starlight",      "body": "#2B2A3A", "frame": "#14131F", "glow": "#F4E7A1"},
    {"tier": 7,  "name": "Resonance",      "body": "#34204A", "frame": "#190E27", "glow": "#D7A6FF"},
    {"tier": 8,  "name": "Singularity",    "body": "#3A1418", "frame": "#16070A", "glow": "#FF7A5E"},
    {"tier": 9,  "name": "Event horizon",  "body": "#0B0D24", "frame": "#03040D", "glow": "#8FA2FF"},
    {"tier": 10, "name": "Continuum",      "body": "#E9EEF7", "frame": "#8C96AB", "glow": "#FFFFFF"},
    {"tier": 11, "name": "Horizon",        "body": "#050507", "frame": "#000000", "glow": "#FFD9A0"},
]

# Discipline accents. The first six bases are the legacy THEMES accents, so
# nothing already shipped changes hue.
DISCIPLINES = {
    "forge":   {"accent": "#D7975C", "chapters": ["workshop", "foundry"]},
    "grid":    {"accent": "#D4AD5B", "chapters": ["power"]},
    "works":   {"accent": "#72AD99", "chapters": ["industry"]},
    "route":   {"accent": "#779ED3", "chapters": ["logistics"]},
    "verdant": {"accent": "#8CC06A", "chapters": ["garden", "kitchen", "life"]},
    "arcana":  {"accent": "#A58CC8", "chapters": ["arcana", "memory"]},
    "matter":  {"accent": "#C6D65A", "chapters": ["science"]},
    "arms":    {"accent": "#CF6A62", "chapters": ["arsenal"]},
    "aether":  {"accent": "#8FC7EA", "chapters": ["orbit"]},
    "dawn":    {"accent": "#FFC57A", "chapters": ["horizon"]},
}

NEUTRAL_MACHINE = "#60B2BB"
NEUTRAL_GUIDE = "#83B6C2"

# State lamps: global, never recoloured.
LAMPS = {"run": "#6CE08A", "idle": "#F2B84B", "fault": "#E5534B", "locked": "#5B6470"}
INK = "#12141A"
PAPER = "#E8E4D8"


def ramp(base):
    """Four accent stops: shadow, base, light, signal."""
    return {
        "shadow": hexcolor(shade(base, -28)),
        "base": base,
        "light": hexcolor(shade(base, 25)),
        "signal": hexcolor(shade(base, 80)),
    }


def as_json():
    """Serializable palette table for Java (horizons/palette.json)."""
    return {
        "tiers": TIERS,
        "disciplines": {key: {"accent": d["accent"], "chapters": d["chapters"],
                              "ramp": ramp(d["accent"])}
                        for key, d in DISCIPLINES.items()},
        "neutral": {"machine": NEUTRAL_MACHINE, "guide": NEUTRAL_GUIDE},
        "lamps": LAMPS,
        "ink": INK,
        "paper": PAPER,
    }
