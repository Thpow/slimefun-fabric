#!/usr/bin/env python3
"""Cross-checks upstream Slimefun4 armor potion effects against our items.json
armor_effects data (paren-balanced constructor extraction; catches the
bee-boots bug class: engine wired but data annotation missing)."""
import re, json, sys

SETUP = '/home/ubuntu/repos/upstream/slimefun4/src/main/java/io/github/thebusybiscuit/slimefun4/implementation/setup/SlimefunItemSetup.java'
ITEMS = '/home/ubuntu/repos/slimefun-fabric/src/main/resources/slimefun/items.json'

def constructors(src, classname):
    out = []
    for m in re.finditer(r'new ' + classname + r'\(', src):
        i = m.end() - 1; depth = 0; start = i
        while i < len(src):
            c = src[i]
            if c == '(': depth += 1
            elif c == ')':
                depth -= 1
                if depth == 0:
                    out.append(src[start:i+1]); break
            i += 1
    return out

def main():
    src = open(SETUP).read()
    CLASSES = ['SlimefunArmorPiece','HazmatArmorPiece','LongFallBoots','RainbowArmorPiece',
               'EnderBoots','FarmerShoes','StomperBoots','Parachute','ElytraCap']
    upstream = {}
    for cls in CLASSES:
        for body in constructors(src, cls):
            idm = re.search(r'SlimefunItems\.([A-Z0-9_]+)', body)
            if not idm: continue
            arrm = re.search(r'new PotionEffect\[\]\s*\{(.*?)\}', body, re.S)
            effects = []
            if arrm:
                effects = [(e, int(d), int(a)) for e, d, a in
                           re.findall(r'PotionEffect\((?:VersionedPotionEffectType\.|PotionEffectType\.)([A-Z_]+),\s*(\d+),\s*(\d+)', arrm.group(1))]
            upstream[idm.group(1)] = effects
    # registerArmorSet helper sets
    for m in re.finditer(r'registerArmorSet\(', src):
        i = m.end()-1; depth=0; start=i
        while i < len(src):
            c = src[i]
            if c=='(': depth+=1
            elif c==')':
                depth-=1
                if depth==0: break
            i+=1
        body = src[start:i+1]
        nm = re.search(r'"([A-Z_]+)"', body)
        arrm = re.search(r'new PotionEffect\[\]\[\]\s*\{(.*)\}\s*,\s*plugin', body, re.S)
        if not nm or not arrm: continue
        pieces = re.findall(r'new PotionEffect\[\]\s*\{(.*?)\}', arrm.group(1), re.S)
        for piece, slot in zip(pieces, ['HELMET','CHESTPLATE','LEGGINGS','BOOTS']):
            effs = [(e, int(d), int(a)) for e, d, a in
                    re.findall(r'PotionEffect\((?:VersionedPotionEffectType\.|PotionEffectType\.)([A-Z_]+),\s*(\d+),\s*(\d+)', piece)]
            if effs:
                upstream[nm.group(1)+'_'+slot] = effs
    # our ids may differ slightly from upstream (SLIME_STEEL_BOOTS vs SLIME_BOOTS_STEEL)
    ALIASES = {'SLIME_BOOTS_STEEL': 'SLIME_STEEL_BOOTS', 'SLIME_LEGGINGS_STEEL': 'SLIME_STEEL_LEGGINGS'}
    items = json.load(open(ITEMS))
    gaps = 0
    for k, effs in sorted(upstream.items()):
        if not effs: continue
        ours_id = k if k in items else ALIASES.get(k, k)
        ours = (items.get(ours_id) or {}).get('armor_effects') or []
        our_lvls = {(e.get('effect','').upper(), int(e.get('level',1))-1) for e in ours if isinstance(e, dict)}
        for e, d, a in effs:
            if (e, a) not in our_lvls:
                print(f'GAP: {k} (ours:{ours_id}) upstream {e} amp {a} dur {d} — ours: {sorted(our_lvls) or "none"}')
                gaps += 1
    print('armor effect audit:', 'CLEAN' if gaps == 0 else f'{gaps} gaps')
    return 1 if gaps else 0

if __name__ == '__main__':
    sys.exit(main())
