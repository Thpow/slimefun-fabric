"""Mushroom-block multipart carrier family (second custom-block capacity).

The note-block carrier space is exhausted at 111/111 usable states. Mushroom
blocks (brown/red/stem) carry 6 independent boolean face properties = 64
states each. The all-true state (63) is each type's vanilla default - it is
what the vanilla item places - so it is never allocated, leaving 63 states
per type, 189 total.

mushroom_carrier_map.json is a committed INPUT: once an id ships with a
(type, bits) pair it never changes, because placed blocks are stored in
worlds as those exact states. Allocation is opt-in: future custom blocks
(T10-T11 casings, remaining Still garden blocks) are appended here manually
or by future tooling - existing blocks never migrate. Face bits follow the
order north=1, east=2, south=4, west=8, up=16, down=32.

Pack side: multipart blockstates support exact multi-property conditions, so
each type's blockstate file is rewritten into a full 64-combination
enumeration. Unallocated combinations replicate vanilla rendering exactly
(per-face cap/stem quads where true, pore quads where false - the same
composition vanilla assembles from single-face template models); allocated
combinations apply the slimefun model instead.
"""
import json
import os

TYPES = {
    "brown": "brown_mushroom_block",
    "red": "red_mushroom_block",
    "stem": "mushroom_stem",
}
TYPE_ORDER = ["brown", "red", "stem"]
FACES = ["north", "east", "south", "west", "up", "down"]
DEFAULT_BITS = 63  # all faces true: vanilla default state, never allocated

MAP_INPUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                         "mushroom_carrier_map.json")

# vanilla per-face rotations replicating the stock multipart composition:
# cap/stem quads use uvlock rotations, pore quads the same rotations without uvlock
CAP_ROT = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270},
           "up": {"x": 270}, "down": {"x": 90}}


def load_committed(path=MAP_INPUT):
    if not os.path.exists(path):
        return {}
    with open(path) as f:
        raw = json.load(f)
    return {k: v for k, v in raw.items() if not k.startswith("_")}


def allocate(ids, path=MAP_INPUT):
    """Append-only allocation for explicitly listed ids. ids is a dict
    id -> preferred type (brown/red/stem); existing assignments win."""
    committed = load_committed(path)
    carrier_map = dict(committed)
    used = {(t, b) for t, b in committed.values()}
    cursors = {t: 0 for t in TYPE_ORDER}
    for mid in sorted(ids):
        if mid in carrier_map:
            continue
        t = ids[mid]
        if t not in TYPES:
            raise SystemExit("mushroom carrier %s: unknown type %r" % (mid, t))
        while cursors[t] < 64:
            bits = cursors[t]
            cursors[t] += 1
            if bits != DEFAULT_BITS and (t, bits) not in used:
                break
        else:
            raise SystemExit("mushroom carrier capacity exhausted for type " + t)
        carrier_map[mid] = [t, bits]
        used.add((t, bits))
    if carrier_map != committed:
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            json.dump(carrier_map, f, indent=1)
        print("mushroom_carrier_map.json: extended to", len(carrier_map), "entries (append-only)")
    return carrier_map


def vanilla_model_name(block_type, bits):
    return "slimefun:block/mushroom/%s_%d" % (block_type, bits)


def vanilla_composed_model(block_type, bits):
    """A single cube element whose six faces pick cap/stem or pore textures
    per the combination's bits. Multipart apply arrays are weighted random
    alternatives, NOT simultaneous compositions (same trap as sounds.json
    layering), so vanilla rendering cannot be replicated with per-face apply
    lists - the combination needs one composed model. Texture orientation
    note: vanilla achieves upright cap textures through uvlock rotations of a
    single-face template; assigning textures per cube face directly is
    visually identical for the non-directional cap/pore textures."""
    cap = "minecraft:block/" + TYPES[block_type]
    inside = "minecraft:block/mushroom_block_inside"
    faces = {}
    for index, face in enumerate(FACES):
        faces[face] = {
            "texture": "#cap" if bits & (1 << index) else "#inside",
            "cullface": face,
        }
    return {
        "textures": {"particle": cap, "cap": cap, "inside": inside},
        "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}],
    }


def _when(bits):
    return {face: ("true" if bits & (1 << index) else "false")
            for index, face in enumerate(FACES)}


def build_blockstates(carrier_map):
    """Full 64-combination exact enumeration per type. Returns
    block type -> blockstate document."""
    allocated = {}
    for mid, (t, bits) in carrier_map.items():
        allocated[(t, bits)] = "slimefun:block/" + mid.lower()
    docs = {}
    for t in TYPE_ORDER:
        multipart = []
        for bits in range(64):
            model = allocated.get((t, bits)) or vanilla_model_name(t, bits)
            multipart.append({"apply": {"model": model}, "when": _when(bits)})
        docs[TYPES[t]] = {"multipart": multipart}
    return docs


JAVA_TEMPLATE = '''package com.slimefun.fabric;

import java.util.Map;

/** Generated by tools/guitex/generate.py - mushroom-block multipart carrier states. */
public final class MushroomCarriers {
    private MushroomCarriers() {}
    /** Face bit order: north=1, east=2, south=4, west=8, up=16, down=32. */
    public record Carrier(String block, int bits) {}
    public static final Map<String, Carrier> MAP = Map.ofEntries(
%s
    );
}
'''

EMPTY_JAVA_TEMPLATE = '''package com.slimefun.fabric;

import java.util.Map;

/** Generated by tools/guitex/generate.py - mushroom-block multipart carrier states. */
public final class MushroomCarriers {
    private MushroomCarriers() {}
    /** Face bit order: north=1, east=2, south=4, west=8, up=16, down=32. */
    public record Carrier(String block, int bits) {}
    public static final Map<String, Carrier> MAP = Map.of();
}
'''


def write_carriers_java(carrier_map, repo):
    entries = []
    for i, (mid, (t, bits)) in enumerate(sorted(carrier_map.items())):
        comma = "," if i < len(carrier_map) - 1 else ""
        entries.append('            Map.entry("%s", new Carrier("%s", %d))%s'
                       % (mid, t, bits, comma))
    path = os.path.join(repo, "src/main/java/com/slimefun/fabric/MushroomCarriers.java")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        if entries:
            f.write(JAVA_TEMPLATE % "\n".join(entries))
        else:
            f.write(EMPTY_JAVA_TEMPLATE)
    print("MushroomCarriers.java:", len(carrier_map), "entries")


def write_blockstates(carrier_map, out):
    """Write the three enumerated blockstate files plus the composed vanilla
    replication models for every unallocated combination."""
    docs = build_blockstates(carrier_map)
    count = 0
    models = 0
    allocated = {(t, b) for t, b in carrier_map.values()}
    for block, doc in docs.items():
        path = os.path.join(out, "assets/minecraft/blockstates", block + ".json")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            json.dump(doc, f, indent=1)
        count += len(doc["multipart"])
    for t in TYPE_ORDER:
        for bits in range(64):
            if (t, bits) in allocated:
                continue
            mpath = os.path.join(out, "assets/slimefun/models/block/mushroom",
                                 "%s_%d.json" % (t, bits))
            os.makedirs(os.path.dirname(mpath), exist_ok=True)
            with open(mpath, "w") as f:
                json.dump(vanilla_composed_model(t, bits), f, indent=1)
            models += 1
    print("mushroom blockstates:", count, "enumerated combinations across", len(docs),
          "types,", models, "vanilla replication models")
