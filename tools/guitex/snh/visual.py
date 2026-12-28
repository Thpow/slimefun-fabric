"""Resolve tier + discipline + casing family for every machine ID.

Reads horizons/visual.json plus the atlas, recipes and addon data. Resolution
order (art direction section 6): override -> shelf tier -> chapter ->
default T2 neutral. Family comes from the discipline via disciplineFamily,
with capacitors forced to the storage family.
"""
import json
import os

from . import palette

VISUAL_PATH = "src/main/resources/slimefun/horizons/visual.json"


def load(repo):
    path = os.path.join(repo, VISUAL_PATH)
    if not os.path.exists(path):
        return None
    with open(path) as f:
        return json.load(f)


def palette_json():
    return palette.as_json()


def _load_json(repo, rel):
    with open(os.path.join(repo, rel)) as f:
        return json.load(f)


def _out_id(recipe):
    out = recipe.get("out")
    if isinstance(out, str):
        return out
    if isinstance(out, dict):
        return out.get("sf") or out.get("item")
    return None


def item_groups(repo):
    """item id -> recipe group, first recipe that outputs the item wins."""
    groups = {}
    recipes = _load_json(repo, "src/main/resources/slimefun/recipes.json")
    for recipe in recipes:
        out = _out_id(recipe)
        if out and out not in groups:
            groups[out] = recipe.get("group")
    index = _load_json(repo, "src/main/resources/slimefun/addons/index.json")
    for addon in index:
        data = _load_json(repo, "src/main/resources/slimefun/addons/%s.json" % addon)
        for recipe in data.get("recipes", []):
            out = _out_id(recipe)
            if out and out not in groups:
                groups[out] = recipe.get("group")
    return groups


def chapter_tables(repo):
    """group key -> (chapter id, shelf name) from the atlas."""
    atlas = _load_json(repo, "src/main/resources/slimefun/horizons/atlas.json")
    by_group = {}
    for chapter in atlas:
        for shelf, groups in chapter["shelves"].items():
            for group in groups:
                by_group.setdefault(group, (chapter["id"], shelf))
    return by_group


HATCH_MUSHROOM_TYPES = {
    "HZ_INPUT_BUS": "brown",
    "HZ_OUTPUT_BUS": "red",
    "HZ_ENERGY_HATCH": "stem",
}
MUSHROOM_BASES = {
    "brown": "BROWN_MUSHROOM_BLOCK",
    "red": "RED_MUSHROOM_BLOCK",
    "stem": "MUSHROOM_STEM",
}


def mushroom_carrier_ids(items_map):
    return {mid: mtype for mid, mtype in HATCH_MUSHROOM_TYPES.items()
            if items_map.get(mid, {}).get("base") == MUSHROOM_BASES[mtype]}


def extra_carrier_ids(items_map):
    hatch_ids = set(HATCH_MUSHROOM_TYPES)
    return sorted(mid for mid, data in items_map.items()
                  if mid in hatch_ids
                  or data.get("base") == "NOTE_BLOCK" and mid.startswith("SNH_CASING_T"))


# Port of ComputerGui.familyFor: what the machine functionally IS. Mapped onto
# the SNH disciplines per the art direction table (forge replaces furnace,
# route replaces crafter, arcana replaces magic, grid replaces energy).
FUNCTIONAL = [
    (("FURNACE", "SMELT", "OVEN", "FORGE", "KILN", "HEATER", "FREEZER", "FOUNDRY",
      "CRUCIBLE", "DRIER", "COMPOSTER", "FABRICATOR", "BREWER", "PRESS", "INGOT_FACTORY"),
     ("forge", "thermal")),
    (("ENCHANT", "MAGIC", "ALTAR", "RITUAL", "SPELL", "ARCANE", "INFUSER", "WAND",
      "STAVE", "BINDER", "QUIRP", "OSCILLATOR"),
     ("arcana", "arcane")),
    (("GENERATOR", "SOLAR", "REACTOR", "CAPACITOR", "BATTERY", "TURBINE", "POWER",
      "ENERGY", "CHARGING", "TRANSMITTER", "PUMP"),
     ("grid", "power")),
    (("CRAFT", "ASSEMBL", "CONSTRUCT", "WORKBENCH", "BUILDER", "GEO_MINER",
      "COLLECTOR", "GROWTH", "PAN", "WASHER"),
     ("route", "logistics")),
    (("GRIND", "CRUSH", "MILL", "PULVER", "PRESS", "COMPACT", "EXTRACT", "QUARRY",
      "MINER", "DRILL", "SAW", "PRESS", "ANVIL"),
     ("works", "industry")),
]


def functional_look(machine_id):
    upper = machine_id.upper()
    for needles, look in FUNCTIONAL:
        if any(needle in upper for needle in needles):
            return look
    return None, None


def resolve_all(vis, machine_ids, repo):
    groups = item_groups(repo)
    by_group = chapter_tables(repo)
    chapter_tier = vis["chapterTier"]
    chapter_disc = vis["chapterDiscipline"]
    shelf_tier = vis.get("shelfTier", {})
    disc_family = vis["disciplineFamily"]
    overrides = vis.get("overrides", {})
    casings = vis.get("snhCasings", {})

    resolved = {}
    for mid in machine_ids:
        look = {}
        if mid in overrides:
            look.update(overrides[mid])
        group = groups.get(mid)
        chapter = by_group.get(group, (None, None))[0] if group else None
        if "tier" not in look:
            if group in shelf_tier:
                look["tier"] = shelf_tier[group]
            elif chapter is not None:
                look["tier"] = chapter_tier.get(chapter, vis["defaultTier"])
            else:
                look["tier"] = vis["defaultTier"]
        func_disc, func_family = functional_look(mid)
        if "discipline" not in look:
            look["discipline"] = func_disc or (chapter_disc.get(chapter) if chapter else None)
        if mid in casings.get("ids", []):
            look["tier"] = int(mid.rsplit("_T", 1)[1])
            look["family"] = casings.get("family", "horizon")
        elif "family" in look:
            pass  # explicit per-machine override wins
        elif mid.endswith("CAPACITOR") or "CAPACITOR" in mid:
            look["family"] = vis.get("familyOverrides", {}).get("capacitors", "storage")
        else:
            look["family"] = disc_family.get(look["discipline"], vis["defaultFamily"])
        look["tier"] = max(0, min(11, int(look["tier"])))
        resolved[mid] = look
    # tooltip tier lookup (J8) needs override entries even when the id is not a
    # carrier machine — e.g. INFINITY_FORGE is a PLAYER_HEAD multiblock part but
    # still tier 5. Non-carrier ids resolve tier/discipline only; family is
    # irrelevant (no casing) but kept for a uniform table.
    for mid, override in overrides.items():
        if mid in resolved:
            continue
        look = dict(override)
        if "tier" not in look:
            look["tier"] = vis["defaultTier"]
        if "discipline" not in look:
            look["discipline"] = None
        if "family" not in look:
            look["family"] = vis["defaultFamily"]
        look["tier"] = max(0, min(11, int(look["tier"])))
        resolved[mid] = look
    return resolved
