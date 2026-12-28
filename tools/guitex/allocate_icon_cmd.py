"""Allocate reserved-range custom model data for material icons.

model_data.json is append-only: values are baked into items already in
player inventories. This is the ONLY supported way to add assignments —
it never touches an id that already has one, picks the lowest free value
in the SNH reserved range, and appends to model_data.json and
model_data_baseline.json together so DataLint's append-only guard passes.

Usage: python3 tools/guitex/allocate_icon_cmd.py [ID ...]
With no arguments, allocates for every horizons/materials.json entry
that lacks one.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MD = ROOT / "src/main/resources/slimefun/model_data.json"
BASELINE = ROOT / "src/main/resources/slimefun/model_data_baseline.json"
RESERVED_LO, RESERVED_HI = 2400000, 2409999


def load_flat(path):
    """Parse the flat one-key-per-line file. Refuses anything else: silently
    skipping entries the regex misses would erase them on rewrite and free
    their numbers for reuse."""
    entries = []
    for line in path.read_text().splitlines():
        stripped = line.strip()
        if stripped in ("{", "}", ""):
            continue
        m = re.match(r'^\s*"([^"]+)"\s*:\s*(\d+)\s*,?\s*$', line)
        if not m:
            raise SystemExit(
                "%s: line not in flat one-key-per-line format, refusing to rewrite: %r"
                % (path, line.strip()[:80]))
        entries.append((m.group(1), int(m.group(2))))
    keys = [k for k, _ in entries]
    if len(keys) != len(set(keys)):
        raise SystemExit("%s: duplicate keys present, refusing to rewrite" % path)
    return entries


def write_flat(path, entries):
    lines = ["{"]
    for i, (k, v) in enumerate(entries):
        comma = "," if i < len(entries) - 1 else ""
        lines.append(f'"{k}": {v}{comma}')
    lines.append("}")
    path.write_text("\n".join(lines) + "\n")


def main():
    md = load_flat(MD)
    baseline = load_flat(BASELINE)
    have = {k for k, _ in md}
    used = {v for _, v in md}

    if len(sys.argv) > 1:
        wanted = sys.argv[1:]
    else:
        mats = json.loads((ROOT / "src/main/resources/slimefun/horizons/materials.json").read_text())
        wanted = sorted(mats["items"])

    added = 0
    skipped = []
    for item_id in wanted:
        if item_id in have:
            skipped.append(item_id)
            continue
        cmd = RESERVED_LO
        while cmd in used:
            cmd += 1
        if cmd > RESERVED_HI:
            print("ERROR: reserved range exhausted")
            return 1
        md.append((item_id, cmd))
        baseline.append((item_id, cmd))
        used.add(cmd)
        have.add(item_id)
        added += 1
        print(f"{item_id}: {cmd}")

    if added:
        write_flat(MD, md)
        write_flat(BASELINE, baseline)
    print(f"allocated {added}, skipped {len(skipped)} already-assigned")
    return 0


if __name__ == "__main__":
    sys.exit(main())
