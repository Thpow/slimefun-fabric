#!/usr/bin/env python3
"""Generate legacy_main_presentation.json from a fixed git ref (default main).

The generated table stores the effective pre-SNH display name/lore only for
items whose canonical presentation changed. Runtime migration uses it as an
exact-match guard: user-renamed or state-bearing stacks do not match and are
left untouched.
"""

import argparse
import glob
import json
import os
import subprocess


def item_map(document):
    if not isinstance(document, dict):
        return {}
    if isinstance(document.get("items"), dict):
        return document["items"]
    if all(isinstance(value, dict) and "base" in value for value in document.values()):
        return document
    return {}


def load_worktree(root):
    out = {}
    files = ["src/main/resources/slimefun/items.json"] + glob.glob(
        os.path.join(root, "src/main/resources/slimefun/addons/*.json"))
    for path in files:
        try:
            with open(path, encoding="utf-8") as handle:
                out.update(item_map(json.load(handle)))
        except (OSError, json.JSONDecodeError):
            pass
    return out


def load_ref(root, ref):
    out = {}
    files = ["src/main/resources/slimefun/items.json"] + [
        os.path.relpath(path, root)
        for path in glob.glob(os.path.join(root, "src/main/resources/slimefun/addons/*.json"))
    ]
    for path in files:
        try:
            text = subprocess.check_output(
                ["git", "show", f"{ref}:{path}"], cwd=root, text=True,
                stderr=subprocess.DEVNULL)
            out.update(item_map(json.loads(text)))
        except (subprocess.CalledProcessError, json.JSONDecodeError):
            pass
    return out


def effective(definition):
    return {
        "name": definition.get("name_en", definition.get("name")),
        "lore": definition.get("lore_en", definition.get("lore", [])),
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--ref", default="main")
    parser.add_argument("--out", default="src/main/resources/slimefun/horizons/legacy_main_presentation.json")
    args = parser.parse_args()
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

    old = load_ref(root, args.ref)
    current = load_worktree(root)
    entries = {}
    for item_id, old_def in old.items():
        if item_id not in current:
            continue
        before = effective(old_def)
        after = effective(current[item_id])
        entry = {}
        if before["name"] != after["name"]:
            entry["name"] = before["name"]
        if before["lore"] != after["lore"]:
            entry["lore"] = before["lore"]
        if entry:
            entries[item_id] = entry

    output = {"sourceRef": args.ref, "items": entries}
    out_path = os.path.join(root, args.out)
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as handle:
        json.dump(output, handle, ensure_ascii=False, indent=1)
        handle.write("\n")
    print(f"wrote {len(entries)} legacy presentation entries to {args.out}")


if __name__ == "__main__":
    main()
