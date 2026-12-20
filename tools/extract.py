#!/usr/bin/env python3
"""Extract Slimefun4 item / recipe / group / machine data into JSON for the Fabric port."""
import json, re, sys, io
from pathlib import Path

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
ROOT = Path(__file__).resolve().parent.parent.parent
OUT = ROOT / "slimefun-fabric" / "src" / "main" / "resources" / "slimefun"
OUT.mkdir(parents=True, exist_ok=True)

SF4 = ROOT / "src/main/java/io/github/thebusybiscuit/slimefun4"

COLOR_CODES = {
    '0': 0x000000, '1': 0x0000AA, '2': 0x00AA00, '3': 0x00AAAA, '4': 0xAA0000,
    '5': 0xAA00AA, '6': 0xFFAA00, '7': 0xAAAAAA, '8': 0x555555, '9': 0x5555FF,
    'a': 0x55FF55, 'b': 0x55FFFF, 'c': 0xFF5555, 'd': 0xFF55FF, 'e': 0xFFFF55,
    'f': 0xFFFFFF, 'r': 0xFFFFFF,
}
STYLE_CODES = {'l': 'bold', 'o': 'italic', 'n': 'underlined', 'm': 'strikethrough', 'k': 'obfuscated'}

def strip_comments(src):
    src = re.sub(r'/\*.*?\*/', '', src, flags=re.S)
    src = re.sub(r'//[^\n]*', '', src)
    return src

def balanced(src, start, open_ch, close_ch):
    """Return index of matching close char for open_ch at src[start]."""
    depth = 0
    instr = False
    i = start
    while i < len(src):
        c = src[i]
        if instr:
            if c == '\\':
                i += 2
                continue
            if c == '"':
                instr = False
        elif c == '"':
            instr = True
        elif c == open_ch:
            depth += 1
        elif c == close_ch:
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return -1

def split_top(args):
    """Split argument text on top-level commas."""
    parts, depth, instr, cur = [], 0, False, []
    i = 0
    while i < len(args):
        c = args[i]
        if instr:
            cur.append(c)
            if c == '\\':
                i += 1
                cur.append(args[i])
            elif c == '"':
                instr = False
        elif c == '"':
            instr = True
            cur.append(c)
        elif c in '([{':
            depth += 1
            cur.append(c)
        elif c in ')]}':
            depth -= 1
            cur.append(c)
        elif c == ',' and depth == 0:
            parts.append(''.join(cur).strip())
            cur = []
        else:
            cur.append(c)
        i += 1
    if cur:
        parts.append(''.join(cur).strip())
    return parts

def strings_in(arg):
    return re.findall(r'"((?:[^"\\]|\\.)*)"', arg)

def unescape(s):
    return s.replace('\\u', '§u').replace('\\"', '"').replace("\\'", "'").replace('\\\\', '\\')

def styled_text(raw):
    """Turn '&x text' into {text, color, italic-ish style dict}."""
    codes = re.findall(r'&([0-9a-fk-or])', raw)
    text = re.sub(r'&[0-9a-fk-or]', '', raw).strip()
    d = {"text": text}
    col = None
    styles = {}
    for c in codes:
        if c in COLOR_CODES and col is None:
            col = COLOR_CODES[c]
        elif c in STYLE_CODES:
            styles[STYLE_CODES[c]] = True
        if c == 'r':
            col = 0xFFFFFF
    if col is not None:
        d["color"] = col
    d.update(styles)
    return d

# ---------- LoreBuilder ----------
lore_builder = {}
lb_src = strip_comments((SF4 / "utils/LoreBuilder.java").read_text(encoding='utf-8'))
for m in re.finditer(r'public static final String (\w+)\s*=\s*"((?:[^"\\]|\\.)*)"', lb_src):
    lore_builder[m.group(1)] = m.group(2)

# ---------- HeadTexture ----------
head_textures = {}
ht_src = strip_comments((SF4 / "utils/HeadTexture.java").read_text(encoding='utf-8'))
for m in re.finditer(r'(\w+)\("([0-9a-f]{64})"\)', ht_src):
    head_textures[m.group(1)] = m.group(2)

# ---------- Items ----------
items_src = strip_comments((SF4 / "implementation/SlimefunItems.java").read_text(encoding='utf-8'))
items = {}        # id -> def
field_to_id = {}  # JAVA_FIELD -> id
item_class = {}   # sf id -> registering class name

EFFECT_ID = {  # legacy PotionEffectType name -> modern effect id
    'SPEED': 'speed', 'SLOW': 'slowness', 'FAST_DIGGING': 'haste', 'SLOW_DIGGING': 'mining_fatigue',
    'INCREASE_DAMAGE': 'strength', 'STRENGTH': 'strength', 'HEAL': 'instant_health', 'HARM': 'instant_damage',
    'JUMP': 'jump_boost', 'JUMP_BOOST': 'jump_boost', 'CONFUSION': 'nausea', 'REGENERATION': 'regeneration',
    'DAMAGE_RESISTANCE': 'resistance', 'FIRE_RESISTANCE': 'fire_resistance',
    'WATER_BREATHING': 'water_breathing', 'INVISIBILITY': 'invisibility', 'BLINDNESS': 'blindness',
    'NIGHT_VISION': 'night_vision', 'HUNGER': 'hunger', 'WEAKNESS': 'weakness', 'POISON': 'poison',
    'WITHER': 'wither', 'HEALTH_BOOST': 'health_boost', 'ABSORPTION': 'absorption',
    'SATURATION': 'saturation', 'GLOWING': 'glowing', 'LEVITATION': 'levitation', 'LUCK': 'luck',
    'UNLUCK': 'unluck', 'SLOW_FALLING': 'slow_falling', 'CONDUIT_POWER': 'conduit_power',
    'DOLPHINS_GRACE': 'dolphins_grace', 'BAD_OMEN': 'bad_omen', 'HERO_OF_THE_VILLAGE': 'hero_of_the_village',
    'HASTE': 'haste', 'MINING_FATIGUE': 'mining_fatigue', 'NAUSEA': 'nausea', 'GLOW': 'glowing'}

for m in re.finditer(r'public static final SlimefunItemStack (\w+)\s*=\s*new SlimefunItemStack\(', items_src):
    field = m.group(1)
    paren = items_src.index('(', m.end() - 1)
    end = balanced(items_src, paren, '(', ')')
    args = split_top(items_src[paren + 1:end])
    if len(args) < 2:
        continue
    idm = re.match(r'"([^"]+)"', args[0])
    if not idm:
        continue
    item_id = idm.group(1)
    base_arg = args[1]
    if base_arg.startswith('Material.'):
        base = base_arg.split('.')[1].strip()
        texture = None
    elif base_arg.startswith('HeadTexture.'):
        base = 'PLAYER_HEAD'
        texture = head_textures.get(base_arg.split('.')[1].strip())
    elif re.match(r'"[0-9a-f]{64}"', base_arg):
        base = 'PLAYER_HEAD'
        texture = base_arg.strip('"')
    elif 'FireworkStar' in base_arg:
        base = 'FIREWORK_STAR'
        texture = None
    elif 'Potion' in base_arg:
        base = 'POTION'
        texture = None
    elif 'LeatherArmor' in base_arg or 'Leather' in base_arg:
        base = 'LEATHER_CHESTPLATE'
        texture = None
    else:
        base = 'SLIME_BALL'
        texture = None
    # Names may be embedded in the base arg (ColoredFireworkStar etc.) or
    # follow it as plain strings, so scan everything after the id.
    strs = [unescape(s) for s in strings_in(' '.join(args[1:]))]
    non_string_refs = re.findall(r'LoreBuilder\.(\w+)', ' '.join(args[1:]))
    name = styled_text(strs[0]) if strs else {"text": item_id}
    lore = [styled_text(s) for s in strs[1:] if s.strip()]
    for ref in non_string_refs:
        if ref in lore_builder:
            lore.append(styled_text(lore_builder[ref]))
    entry = {"base": base, "name": name}
    if texture:
        entry["texture"] = texture
    if lore:
        entry["lore"] = lore
    # Potion effects baked into the item declaration (juices, drinks)
    effs = [{"effect": EFFECT_ID.get(em.group(1), em.group(1).lower()),
             "duration": int(em.group(2)), "level": int(em.group(3)) + 1}
            for em in re.finditer(
                r'new PotionEffect\((?:PotionEffectType|VersionedPotionEffectType)\.(\w+),\s*(\d+),\s*(\d+)',
                items_src[paren:end])]
    if effs:
        entry["effects"] = effs
    items[item_id] = entry
    field_to_id[field] = item_id

# Enchantments added in static blocks: FIELD.addUnsafeEnchantment(Enchantment.X, n)
ench_map = {}
for m in re.finditer(r'(\w+)\.addUnsafeEnchantment\((?:Versioned)?Enchantment\.(\w+),\s*(\d+)', items_src):
    field, ench, lvl = m.group(1), m.group(2), int(m.group(3))
    if field in field_to_id:
        ench_map.setdefault(field_to_id[field], []).append({"id": ench.lower(), "lvl": lvl})
for iid, ench in ench_map.items():
    items[iid]["enchantments"] = ench

# ---------- Item Groups ----------
grp_src = strip_comments((SF4 / "implementation/setup/DefaultItemGroups.java").read_text(encoding='utf-8'))
groups = {}
for m in re.finditer(r'ItemGroup (\w+)\s*=\s*new ItemGroup\(', grp_src):
    field = m.group(1)
    paren = grp_src.index('(', m.end() - 1)
    end = balanced(grp_src, paren, '(', ')')
    args = split_top(grp_src[paren + 1:end])
    key_m = re.search(r'"(\w+)"', args[0]) if args else None
    icon_m = re.search(r'SlimefunItems\.(\w+)|Material\.(\w+)', args[1]) if len(args) > 1 else None
    strs = strings_in(args[1]) if len(args) > 1 else []
    name = styled_text(strs[0]) if strs else {"text": field}
    icon = None
    if icon_m:
        icon = {"sf": field_to_id.get(icon_m.group(1), icon_m.group(1))} if icon_m.group(1) else {"item": icon_m.group(2)}
    if key_m:
        groups[field] = {"key": key_m.group(1), "name": name, "icon": icon}

# ---------- Recipes ----------
setup_src = strip_comments((SF4 / "implementation/setup/SlimefunItemSetup.java").read_text(encoding='utf-8'))
recipes = []     # {type, group, out, outCount, grid:[..x9]}
skipped = []

def parse_slot(tok):
    tok = tok.strip()
    if tok == 'null' or not tok:
        return None
    m = re.match(r'new ItemStack\(Material\.(\w+)(?:,\s*(\d+))?\)', tok)
    if m:
        return {"item": m.group(1), "count": int(m.group(2) or 1)}
    m = re.match(r'new ItemStack\(SlimefunItems\.(\w+)(?:,\s*(\d+))?\)', tok)
    if m:
        return {"sf": field_to_id.get(m.group(1), m.group(1)), "count": int(m.group(2) or 1)}
    m = re.match(r'SlimefunItems\.(\w+)', tok)
    if m:
        return {"sf": field_to_id.get(m.group(1), m.group(1)), "count": 1}
    m = re.match(r'new SlimefunItemStack\(SlimefunItems\.(\w+)(?:,\s*([\w.]+))?\)', tok)
    if m:
        cnt = m.group(2)
        return {"sf": field_to_id.get(m.group(1), m.group(1)),
                "count": int(cnt) if cnt and cnt.isdigit() else (2 if cnt else 1)}
    m = re.match(r'new CustomItemStack\(SlimefunItems\.(\w+)(?:,\s*([\w.]+))?\)', tok)
    if m:
        return {"sf": field_to_id.get(m.group(1), m.group(1)), "count": int(m.group(2) or 1)}
    m = re.search(r'getCustomHead\(HeadTexture\.\w+\.getTexture\(\)\),\s*"([^"]+)"', tok)
    if m:
        # MOB_DROP center slot: entity id comes from the display name
        name = re.sub(r'&[0-9A-FK-ORa-fk-or]', '', m.group(1)).strip()
        return {"mob": name.upper().replace(' ', '_'), "count": 1}
    if tok == 'weaknessPotion':
        return {"item": "POTION", "count": 1, "potion": "weakness"}
    if re.search(r'HeadTexture\.PIGLIN_HEAD', tok):
        return {"item": "PLAYER_HEAD", "count": 1}
    return {"unknown": tok[:40]}

# Every registration is `new Something(...)` containing `itemGroups.X`,
# a `SlimefunItems.Y` output ref, optionally `RecipeType.Z` or an inline
# `new RecipeType(new NamespacedKey(plugin, "name"), ...)`, and a
# `new ItemStack[] {...}` grid. Extra ctor args (backpack size, thrust,
# capacity) may appear before/between these.
# Subclasses that hard-code a RecipeType in their constructor.
CLASS_DEFAULT_TYPE = {
    'ElementalRune': 'ANCIENT_ALTAR',
    'Talisman': 'MAGIC_WORKBENCH',
    'AlloyIngot': 'SMELTERY',
    'SlimefunBow': 'MAGIC_WORKBENCH',
    'RestoredBackpack': 'NULL',
}

for m in re.finditer(r'new (\w+)\(', setup_src):
    cls = m.group(1)
    paren = setup_src.index('(', m.end() - 1)
    end = balanced(setup_src, paren, '(', ')')
    if end == -1:
        continue
    args = split_top(setup_src[paren + 1:end])
    group = out_id = rtype = None
    out_count = 1
    grid = None
    for a in args:
        gm = re.fullmatch(r'itemGroups\.(\w+)', a)
        if gm:
            group = gm.group(1)
            continue
        if out_id is None:
            om = re.match(r'(?:new SlimefunItemStack\()?\s*SlimefunItems\.(\w+)(?:\s*,\s*(\d+))?', a)
            if om:
                out_id = field_to_id.get(om.group(1), om.group(1))
                out_count = int(om.group(2) or 1)
                continue
        tm = re.fullmatch(r'RecipeType\.(\w+)', a)
        if tm:
            rtype = tm.group(1)
            continue
        km = re.search(r'NamespacedKey\(plugin,\s*"(\w+)"\)', a)
        if 'RecipeType' in a and km:
            rtype = km.group(1).upper()
            continue
        if a.lstrip().startswith('new ItemStack[]') and '{' in a:
            brace = a.index('{')
            slots = split_top(a[brace + 1:balanced(a, brace, '{', '}')])
            grid = [parse_slot(t) for t in slots]
    if group is None or out_id is None or grid is None:
        continue
    if len(grid) > 9:
        grid = grid[:9]
    while len(grid) < 9:
        grid.append(None)
    recipes.append({"type": rtype or CLASS_DEFAULT_TYPE.get(cls, "ENHANCED_CRAFTING_TABLE"),
                    "group": group, "out": out_id, "outCount": out_count, "grid": grid})
    item_class.setdefault(out_id, cls)

# ---------- Machine default recipes (pairs) ----------
machine_defaults = {}
mb_dir = SF4 / "implementation/items/multiblocks"
for f in mb_dir.glob("*.java"):
    src = strip_comments(f.read_text(encoding='utf-8'))
    m = re.search(r'void registerDefaultRecipes\([^)]*\)\s*\{', src)
    if not m:
        continue
    end = balanced(src, src.index('{', m.end() - 1), '{', '}')
    body = src[src.index('{', m.end() - 1) + 1:end]
    toks = re.findall(r'recipes\.add\((.*?)\)\s*;', body, re.S)
    pairs = []
    for i in range(0, len(toks) - 1, 2):
        inp, outp = parse_slot(toks[i]), parse_slot(toks[i + 1])
        if inp and outp:
            pairs.append({"in": inp, "out": outp})
    if pairs:
        machine_defaults[f.stem] = pairs

# ---------- Electric machines & energy ----------
# Chained setters after each `new X(...)` call give energy config; leading
# ints give capacitor capacity / solar day-night production.
electric = {"machineConfig": {}, "generators": {}, "capacitors": {},
            "machineRecipes": {}, "fuels": {}, "classes": {}}
gadgets = {}  # sf id -> thrust/speed/capacity (Jetpack, JetBoots, MultiTool)

cls_items = {}   # class name -> [item ids]
for m in re.finditer(r'new (\w+)\(', setup_src):
    cls = m.group(1)
    paren = setup_src.index('(', m.end() - 1)
    end = balanced(setup_src, paren, '(', ')')
    if end == -1:
        continue
    args = split_top(setup_src[paren + 1:end])
    group = out_id = None
    leading_ints = []
    seen_item = False
    for a in args:
        if re.fullmatch(r'itemGroups\.\w+', a):
            continue
        if not seen_item and re.fullmatch(r'\d+', a.strip()):
            leading_ints.append(int(a.strip()))
            continue
        if out_id is None:
            om = re.match(r'(?:new SlimefunItemStack\()?\s*SlimefunItems\.(\w+)', a)
            if om:
                out_id = field_to_id.get(om.group(1), om.group(1))
                seen_item = True
    if out_id is None:
        continue
    cls_items.setdefault(cls, []).append(out_id)

    # chained setters + anonymous-class overrides between ctor close and .register
    tail = setup_src[end:setup_src.find('.register', end)] if '.register' in setup_src[end:end + 800] else ''
    cfg = {}
    for sm in re.finditer(r'\.set(\w+)\((\d+)\)', tail):
        cfg[sm.group(1)] = int(sm.group(2))
    for om in re.finditer(r'(getEnergyProduction|getCapacity|getDayEnergy|getNightEnergy|getEnergyConsumption|getProcessingSpeed)\(\)\s*\{\s*return\s*(\d+)', tail):
        cfg[om.group(1)[3:]] = int(om.group(2))

    if cls == 'Capacitor' and leading_ints:
        electric['capacitors'][out_id] = leading_ints[0]
    elif cls == 'SolarGenerator' and len(leading_ints) >= 2:
        electric['generators'][out_id] = {"day": leading_ints[0], "night": leading_ints[1],
                                          "capacity": cfg.get('Capacity', 0), "kind": "solar"}
    elif 'EnergyProduction' in cfg:
        electric['generators'][out_id] = {"production": cfg['EnergyProduction'],
                                          "capacity": cfg.get('Capacity', 0), "kind": cls}
    if 'EnergyConsumption' in cfg:
        electric['machineConfig'][out_id] = {
            "capacity": cfg.get('Capacity', 0),
            "energy": cfg['EnergyConsumption'],
            "speed": cfg.get('ProcessingSpeed', 1),
            "class": cls}
        electric['classes'][out_id] = cls

    # Gadgets: trailing numeric args after the recipe grid (thrust/speed, capacity)
    tail_nums = [float(a) for a in args
                 if re.fullmatch(r'\d+(?:\.\d+)?', a.strip())][-2:]
    if cls == 'Jetpack' and len(tail_nums) >= 2:
        gadgets[out_id] = {"thrust": tail_nums[0], "capacity": tail_nums[1]}
    elif cls == 'JetBoots' and len(tail_nums) >= 2:
        gadgets[out_id] = {"speed": tail_nums[0], "capacity": tail_nums[1]}
    elif cls == 'MultiTool' and tail_nums:
        gadgets[out_id] = {"capacity": tail_nums[-1]}
    elif cls == 'SolarHelmet' and tail_nums:
        gadgets[out_id] = {"chargeRate": tail_nums[-1]}

    # SlimefunArmorPiece/HazmatArmorPiece: trailing `new PotionEffect[] {...}` arg
    if cls in ('SlimefunArmorPiece', 'HazmatArmorPiece') and out_id:
        effs = [{"effect": EFFECT_ID.get(em.group(1), em.group(1).lower()),
                 "duration": int(em.group(2)), "level": int(em.group(3)) + 1}
                for em in re.finditer(
                    r'new PotionEffect\((?:PotionEffectType|VersionedPotionEffectType)\.(\w+),\s*(\d+),\s*(\d+)',
                    ' '.join(args[2:]))]
        if effs:
            items.setdefault(out_id, {})["armor_effects"] = effs
            item_class.setdefault(out_id, 'SlimefunArmorPiece')

# registerRecipe(sec, in[], out[]) + registerFuel(MachineFuel(sec, stack))
def parse_stack_array(src):
    brace = src.index('{')
    end = balanced(src, brace, '{', '}')
    return [parse_slot(t) for t in split_top(src[brace + 1:end])]

elec_dir = SF4 / "implementation/items/electric"
for f in elec_dir.rglob("*.java"):
    src = strip_comments(f.read_text(encoding='utf-8'))
    cls = f.stem
    # registerRecipe(4, new ItemStack[]{...}, new ItemStack[]{...})
    for m in re.finditer(r'registerRecipe\(', src):
        paren = src.index('(', m.end() - 1)
        end = balanced(src, paren, '(', ')')
        args = split_top(src[paren + 1:end])
        if not args or not re.fullmatch(r'\d+', args[0].strip()):
            continue
        if len(args) < 3 or '{' not in args[1] or '{' not in args[2]:
            continue
        ins = [s for s in parse_stack_array(args[1]) if s]
        outs = [s for s in parse_stack_array(args[2]) if s]
        if ins and outs:
            electric['machineRecipes'].setdefault(cls, []).append(
                {"seconds": int(args[0]), "in": ins, "out": outs})
    # addRecipe(sec, <stack>, <stack>) — single-stack wrapper (ElectricPress)
    for m in re.finditer(r'addRecipe\(', src):
        paren = src.index('(', m.end() - 1)
        end = balanced(src, paren, '(', ')')
        args = split_top(src[paren + 1:end])
        if len(args) != 3 or not re.fullmatch(r'\d+', args[0].strip()):
            continue
        ins = [s for s in (parse_slot(args[1]),) if s]
        outs = [s for s in (parse_slot(args[2]),) if s]
        if ins and outs:
            electric['machineRecipes'].setdefault(cls, []).append(
                {"seconds": int(args[0]), "in": ins, "out": outs})
    # registerFuel(new MachineFuel(n, <stack>))
    for m in re.finditer(r'registerFuel\(', src):
        paren = src.index('(', m.end() - 1)
        end = balanced(src, paren, '(', ')')
        inner = src[paren + 1:end]
        fm = re.match(r'new MachineFuel\(\s*(\d+)\s*,', inner)
        if not fm:
            continue
        mp = inner.index('(', inner.index('MachineFuel'))
        mend = balanced(inner, mp, '(', ')')
        margs = split_top(inner[mp + 1:mend])
        slot = parse_slot(margs[1]) if len(margs) > 1 else None
        if slot:
            slot['seconds'] = int(margs[0])
            if len(margs) > 2 and margs[2].strip() != 'null':
                byproduct = parse_slot(margs[2])
                if byproduct:
                    slot['byproduct'] = byproduct
            electric['fuels'].setdefault(cls, []).append(slot)
    # tag-based fuels: for (Material mat : Tag.X.getValues()) registerFuel(new MachineFuel(n, ...))
    for m in re.finditer(r'Tag\.(\w+)\.getValues\(\)\s*\)\s*\{\s*registerFuel\(\s*new MachineFuel\(\s*(\d+)', src):
        electric['fuels'].setdefault(cls, []).append(
            {"tag": m.group(1), "seconds": int(m.group(2))})
    # class-level energy overrides (assemblers etc. define getEnergyConsumption
    # / getCapacity as plain methods, not chained setters in setup)
    overrides = {}
    for om in re.finditer(r'(getEnergyConsumption|getCapacity|getEnergyProduction|getProcessingSpeed)\(\)\s*\{?\s*return\s*(\d+)', src):
        overrides[om.group(1)[3:]] = int(om.group(2))
    if overrides and cls in cls_items and 'EnergyConsumption' in overrides:
        for oid in cls_items[cls]:
            if oid not in electric['machineConfig']:
                electric['machineConfig'][oid] = {
                    "capacity": overrides.get('Capacity', 0),
                    "energy": overrides['EnergyConsumption'],
                    "speed": overrides.get('ProcessingSpeed', 1),
                    "class": cls}
                electric['classes'][oid] = cls

# Rechargeable items whose capacity is a class constant, not a ctor arg
gadgets.setdefault('PORTABLE_TELEPORTER', {"capacity": 50})

electric['gadgets'] = gadgets
OUT.joinpath("electric.json").write_text(
    json.dumps(electric, ensure_ascii=False, indent=1), encoding='utf-8')
print(f"electric: {len(electric['machineConfig'])} machines, "
      f"{len(electric['generators'])} generators, {len(electric['capacitors'])} capacitors, "
      f"{sum(len(v) for v in electric['machineRecipes'].values())} machine recipes, "
      f"{sum(len(v) for v in electric['fuels'].values())} fuels")

# ---------- Machine structures ----------
machines = {}
for f in mb_dir.glob("*.java"):
    src = strip_comments(f.read_text(encoding='utf-8'))
    m = re.search(r'super\(\s*itemGroup,\s*item,\s*new ItemStack\[\]\s*\{', src)
    if not m:
        continue
    brace = src.index('{', m.end() - 1)
    end = balanced(src, brace, '{', '}')
    grid_src = src[brace + 1:end]
    slots = split_top(grid_src)
    trigger = re.search(r'BlockFace\.(\w+)\s*\)\s*;', src[end:end + 200])
    def mat_of(tok):
        mm = re.search(r'Material\.(\w+)', tok)
        return mm.group(1) if mm else None
    machines[f.stem] = {
        "grid": [mat_of(t) for t in slots],
        "trigger": trigger.group(1) if trigger else "SELF",
    }

# ---------- Backpacks: new SlimefunBackpack(size, itemGroups.X, SlimefunItems.Y, ...) ----------
backpacks = {}
for m in re.finditer(
        r'new (?:SlimefunBackpack|Cooler|EnderBackpack|PlayerChest)\(\s*(\d+)?\s*,\s*itemGroups\.\w+,\s*SlimefunItems\.(\w+)',
        setup_src):
    size = int(m.group(1)) if m.group(1) else -1
    fid = field_to_id.get(m.group(2), m.group(2))
    backpacks[fid] = size
print("backpacks:", backpacks)

# ---------- Talismans ----------
# new Talisman(item, grid, consumable, cancelEvent, "suffix", [chance,] PotionEffect...)
talismans = {}
for m in re.finditer(r'new (Talisman|EnderTalisman|MagicianTalisman)\(', setup_src):
    cls = m.group(1)
    paren = setup_src.index('(', m.end() - 1)
    end = balanced(setup_src, paren, '(', ')')
    args = split_top(setup_src[paren + 1:end])
    item_m = re.match(r'(?:new SlimefunItemStack\()?\s*SlimefunItems\.(\w+)', args[0])
    if not item_m:
        continue
    sf_id = field_to_id.get(item_m.group(1), item_m.group(1))
    tail_args = args[2:]  # after item + grid
    flags = [a for a in tail_args if a.strip() in ('true', 'false')]
    strs = [re.sub(r'^"|"$', '', s) for s in tail_args if s.strip().startswith('"')]
    ints = [int(a) for a in tail_args if re.fullmatch(r'\d+', a.strip())]
    effects = []
    for em in re.finditer(r'new PotionEffect\((?:PotionEffectType|VersionedPotionEffectType)\.(\w+),\s*(\d+),\s*(\d+)', ' '.join(tail_args)):
        eff = EFFECT_ID.get(em.group(1), em.group(1).lower())
        effects.append({"effect": eff, "duration": int(em.group(2)), "level": int(em.group(3)) + 1})
    talismans[sf_id] = {
        "consume": flags[0] == 'true' if flags else True,
        "cancelEvent": flags[1] == 'true' if len(flags) > 1 else True,
        "suffix": strs[0] if strs else '',
        "chance": ints[0] if ints else 100,
        "effects": effects,
    }
OUT.joinpath("talismans.json").write_text(json.dumps(talismans, ensure_ascii=False, indent=1), encoding='utf-8')

# ---------- Armor sets: registerArmorSet(group, base, items[], "SYNTAX", vanilla, PotionEffect[][], plugin) ----------
# Standard vanilla armor grids keyed on the shared base component.
ARMOR_GRIDS = {
    0: [1, 1, 1, 1, 0, 1, 0, 0, 0],  # helmet
    1: [1, 0, 1, 1, 1, 1, 1, 1, 1],  # chestplate
    2: [1, 1, 1, 1, 0, 1, 1, 0, 1],  # leggings
    3: [0, 0, 0, 1, 0, 1, 1, 0, 1],  # boots
}
for m in re.finditer(r'registerArmorSet\(', setup_src):
    paren = setup_src.index('(', m.end() - 1)
    end = balanced(setup_src, paren, '(', ')')
    body = setup_src[paren + 1:end]
    args = split_top(body)
    if len(args) < 6:
        continue
    base = parse_slot(args[1])
    fields = re.findall(r'SlimefunItems\.(\w+)', args[2])
    syntax = (re.search(r'"(\w+)"', args[3]) or re.search(r'"([^"]+)"', args[3]))
    vanilla = 'true' in args[4]
    # effects[][] arg -> per-slot PotionEffect[] groups
    slot_effects = []
    eff_src = args[5]
    for sm in re.finditer(r'new PotionEffect\[\]\s*\{([^{}]*(?:\{[^{}]*\}[^{}]*)*)\}', eff_src):
        inner = sm.group(1)
        effs = [{"effect": EFFECT_ID.get(em.group(1), em.group(1).lower()),
                 "duration": int(em.group(2)), "level": int(em.group(3)) + 1}
                for em in re.finditer(
                    r'new PotionEffect\((?:PotionEffectType|VersionedPotionEffectType)\.(\w+),\s*(\d+),\s*(\d+)',
                    inner)]
        slot_effects.append(effs)
    for i, field in enumerate(fields[:4]):
        iid = field_to_id.get(field)
        if not iid:
            continue
        item_class.setdefault(iid, 'SlimefunArmorPiece')
        if i < len(slot_effects) and slot_effects[i]:
            items.setdefault(iid, {})["armor_effects"] = slot_effects[i]
        if not vanilla and base:
            grid = [dict(base) if cell else None for cell in ARMOR_GRIDS[i]]
            recipes.append({"type": "ARMOR_FORGE", "group": "armor",
                            "out": iid, "outCount": 1, "grid": grid})

# ---------- merge registering-class into item defs ----------
for iid, cls in item_class.items():
    if iid in items:
        items[iid]["class"] = cls
print(f"talismans: {len(talismans)}")

# ---------- Researches ----------
researches = []
res_src = strip_comments((SF4 / "implementation/setup/ResearchSetup.java").read_text(encoding='utf-8'))
for m in re.finditer(r'register\(', res_src):
    paren = res_src.index('(', m.end() - 1)
    end = balanced(res_src, paren, '(', ')')
    args = split_top(res_src[paren + 1:end])
    if len(args) < 4:
        continue
    key_m = re.match(r'"(\w+)"', args[0])
    rid_m = re.fullmatch(r'\d+', args[1])
    name_strs = strings_in(args[2])
    cost_m = re.fullmatch(r'\d+', args[3])
    if not (key_m and rid_m and name_strs and cost_m):
        continue
    unlocked = []
    for a in args[4:]:
        for sm in re.finditer(r'SlimefunItems\.(\w+)', a):
            unlocked.append(field_to_id.get(sm.group(1), sm.group(1)))
        for qm in re.finditer(r'"([A-Z0-9_]+)"', a):
            unlocked.append(qm.group(1))
    researches.append({"key": key_m.group(1), "id": int(rid_m.group(0)),
                       "name": name_strs[0], "cost": int(cost_m.group(0)), "items": unlocked})

print(f"researches: {len(researches)}  items gated: {sum(len(r['items']) for r in researches)}")
OUT.joinpath("researches.json").write_text(json.dumps(researches, ensure_ascii=False, indent=1), encoding='utf-8')
OUT.joinpath("backpacks.json").write_text(json.dumps(backpacks, ensure_ascii=False, indent=1), encoding='utf-8')
# English display names: humanized ids + curated upstream-name overrides.
EN_NAMES = {
    "GRANDMAS_WALKING_STICK": "Grandma's Walking Stick",
    "GRANDPAS_WALKING_STICK": "Grandpa's Walking Stick",
    "BOOTS_OF_THE_STOMPER": "Boots of the Stomper",
    "PICKAXE_OF_THE_SEEKER": "Pickaxe of the Seeker",
    "PICKAXE_OF_VEIN_MINING": "Pickaxe of Vein Mining",
    "PICKAXE_OF_CONTAINMENT": "Pickaxe of Containment",
    "SWORD_OF_BEHEADING": "Sword of Beheading",
    "SCROLL_OF_DIMENSIONAL_TELEPOSITION": "Scroll of Dimensional Teleposition",
    "TOME_OF_KNOWLEDGE_SHARING": "Tome of Knowledge Sharing",
    "FLASK_OF_KNOWLEDGE": "Flask of Knowledge",
    "FILLED_FLASK_OF_KNOWLEDGE": "Filled Flask of Knowledge",
    "STAFF_ELEMENTAL_WIND": "Elemental Staff - Wind",
    "STAFF_ELEMENTAL_WATER": "Elemental Staff - Water",
    "STAFF_ELEMENTAL_FIRE": "Elemental Staff - Fire",
    "STAFF_ELEMENTAL_STORM": "Elemental Staff - Storm",
    "MAGIC_EYE_OF_ENDER": "Magic Eye of Ender",
    "CAN_OF_OIL": "Can of Oil",
    "BUCKET_OF_OIL": "Bucket of Oil",
    "BUCKET_OF_FUEL": "Bucket of Fuel",
    "CHRISTMAS_PRESENT": "Christmas Present",
    "EASTER_EGG": "Easter Egg",
    "MAGICAL_ZOMBIE_PILLS": "Magical Zombie Pills",
    "STRANGE_NETHER_GOO": "Strange Nether Goo",
    "INFERNAL_BONEMEAL": "Infernal Bonemeal",
    "ELDERLY_RUNE": "Elder Rune",
}
LOWER_WORDS = {"of", "the", "a", "an", "and", "in", "on", "to", "for", "with"}
def humanize(sfid):
    if sfid in EN_NAMES:
        return EN_NAMES[sfid]
    words = sfid.lower().split("_")
    out = []
    for i, w in enumerate(words):
        out.append(w if i and w in LOWER_WORDS else w.capitalize())
    return " ".join(out)
for _id, _def in items.items():
    _def["name_en"] = {"text": humanize(_id),
                       "color": _def.get("name", {}).get("color", 16777215)}

OUT.joinpath("items.json").write_text(json.dumps(items, ensure_ascii=False, indent=1), encoding='utf-8')
OUT.joinpath("groups.json").write_text(json.dumps(groups, ensure_ascii=False, indent=1), encoding='utf-8')
OUT.joinpath("recipes.json").write_text(json.dumps(recipes, ensure_ascii=False, indent=1), encoding='utf-8')
OUT.joinpath("machine_defaults.json").write_text(json.dumps(machine_defaults, ensure_ascii=False, indent=1), encoding='utf-8')
OUT.joinpath("machines.json").write_text(json.dumps(machines, ensure_ascii=False, indent=1), encoding='utf-8')

print(f"items: {len(items)}  groups: {len(groups)}  recipes: {len(recipes)}")
print("machine_defaults:", {k: len(v) for k, v in machine_defaults.items()})
print("machines:", machines)
from collections import Counter
print("recipe types:", Counter(r['type'] for r in recipes))
unknown = [g for r in recipes for g in r['grid'] if g and 'unknown' in g]
print(f"unknown grid slots: {len(unknown)}", unknown[:5])
