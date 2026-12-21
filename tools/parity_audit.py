#!/usr/bin/env python3
"""Parity audit: per-pack mechanic coverage metrics.
Counts per addon pack: items with behavioral annotations, machine types with
configs vs without, typed recipes with processing paths vs dead, and test
coverage mentions. Output: markdown table."""
import json, glob, os, re, sys

root = os.path.join(os.path.dirname(__file__), '..')
os.chdir(root)

BEHAVIOR_KEYS = {'armor_effects','plant','release','effects','soul_jar_souls','radioactive',
                 'sight_ores','gun','grenade','pet_use','daxi_effect','pet_produce',
                 'suit_mechanics','lucky','foxy_mechanics','suit_upgrade','edible','edible_effects',
                 'break_drop','use_craft','combine','capture','set_spawner','enchantments'}

packs = {}
for f in sorted(glob.glob('src/main/resources/slimefun/addons/*.json')):
    try:
        d = json.load(open(f))
    except Exception:
        continue
    if not isinstance(d, dict):
        continue
    name = os.path.basename(f)[:-5]
    items = d.get('items') or {}
    if not isinstance(items, dict):
        items = {}
    recipes = d.get('recipes') or []
    mc = ((d.get('electric') or {}).get('machineConfig') or {})
    gens = ((d.get('electric') or {}).get('generators') or {})
    types = sorted({r.get('type') for r in recipes if isinstance(r, dict)})
    behavioral = sum(1 for it in items.values()
                     if isinstance(it, dict) and any(k in it for k in BEHAVIOR_KEYS))
    packs[name] = {
        'items': len(items),
        'behavioral_items': behavioral,
        'recipes': len(recipes),
        'machine_types': len(mc),
        'generators': len(gens),
        'recipe_types': types,
    }

# core pack
core_items = {}
for f in glob.glob('src/main/resources/slimefun/*.json'):
    if os.path.basename(f) in ('items.json',):
        d = json.load(open(f))
        core_items = d.get('items') or {}

# cross-reference: machine types in core electric
core_elec = json.load(open('src/main/resources/slimefun/electric.json'))
core_mc = core_elec.get('machineConfig') or {}
core_gens = core_elec.get('generators') or {}

total_machines = len(core_mc) + sum(p['machine_types'] for p in packs.values())
total_gens = len(core_gens) + sum(p['generators'] for p in packs.values())

# tests per pack: grep test names for pack prefixes
testsrc = open('src/gametest/java/com/slimefun/fabric/SlimefunGameTest.java').read()
testnames = re.findall(r'public void (\w+)\(GameTestHelper', testsrc)

print('| pack | items | behavioral | recipes | machines | generators | tests* |')
print('|---|---|---|---|---|---|---|')
for name, p in sorted(packs.items()):
    prefix = name.replace('slimefun','').replace('_','')
    ntests = sum(1 for t in testnames if t.lower().startswith(prefix[:6]) or prefix[:6] in t.lower())
    print(f"| {name} | {p['items']} | {p['behavioral_items']} | {p['recipes']} | {p['machine_types']} | {p['generators']} | {ntests} |")
print()
print(f"totals: {sum(p['items'] for p in packs.values())} addon items, "
      f"{sum(p['behavioral_items'] for p in packs.values())} with behavioral annotations, "
      f"{total_machines} machine configs, {total_gens} generators, {len(testnames)} GameTests")
print()
print('* tests counted by name prefix heuristic — approximate')
