"""Stable note-block carrier allocation.

carrier_map.json is a committed INPUT (tools/guitex/carrier_map.json): once an
ID has shipped with an (instrument, note) pair it never changes, because placed
machines are stored in worlds as note-block states. New IDs are appended after
the highest note in use. The generator copies the map into out/ unchanged.
"""
import json
import os

INSTRUMENTS = ["harp", "basedrum", "snare", "hat", "bass", "flute", "bell", "guitar",
               "chime", "xylophone", "iron_xylophone", "cow_bell", "didgeridoo", "bit",
               "banjo", "pling"]

MAP_INPUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                         "carrier_map.json")


def load_committed(path=MAP_INPUT):
    with open(path) as f:
        return json.load(f)


def machine_ids_from_electric(electric, items_map):
    return sorted({
        mid for section in ("machineConfig", "generators", "capacitors")
        for mid in electric.get(section, {}) if items_map.get(mid, {}).get("base") == "NOTE_BLOCK"
    })


def allocate(ids, path=MAP_INPUT):
    """Append-only allocation: keep every committed pair, assign new IDs the
    next free (instrument, note) slots after the highest note in use."""
    committed = load_committed(path)
    carrier_map = dict(committed)
    used = {(inst, note) for inst, note in committed.values()}
    next_index = max((note - 1) * len(INSTRUMENTS) + INSTRUMENTS.index(inst)
                     for inst, note in committed.values()) + 1 if committed else 0
    for mid in sorted(ids):
        if mid in carrier_map:
            continue
        while True:
            inst = INSTRUMENTS[next_index % len(INSTRUMENTS)]
            note = 1 + next_index // len(INSTRUMENTS)
            next_index += 1
            if (inst, note) not in used and note <= 24:
                break
            if note > 24:
                raise SystemExit("carrier capacity exhausted (16 instruments x 24 notes)")
        carrier_map[mid] = [inst, note]
        used.add((inst, note))
    if carrier_map != committed:
        with open(path, "w") as f:
            json.dump(carrier_map, f, indent=1)
        print("carrier_map.json: extended to", len(carrier_map), "entries (append-only)")
    return carrier_map
