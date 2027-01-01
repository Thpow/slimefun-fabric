#!/usr/bin/env python3
"""Append-only compatibility audit for upgrades from the current main branch.

Compares identity/rendering allocations that must never be reassigned for an
existing world: item ids + vanilla bases/head textures, custom model data, and
note-block/mushroom carrier states. Presentation changes are not failures; they
are covered by LegacyCompat's exact-match migration.
"""

import json
import os
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REF = os.environ.get("MAIN_COMPAT_REF", "main")


def item_map(document):
    if not isinstance(document, dict):
        return {}
    if isinstance(document.get("items"), dict):
        return document["items"]
    if all(isinstance(value, dict) and "base" in value for value in document.values()):
        return document
    return {}


def git_text(ref, path):
    return subprocess.check_output(
        ["git", "show", f"{ref}:{path}"], cwd=ROOT, text=True,
        stderr=subprocess.DEVNULL)


def ref_files(ref):
    text = subprocess.check_output(
        ["git", "ls-tree", "-r", "--name-only", ref, "src/main/resources/slimefun"],
        cwd=ROOT, text=True, stderr=subprocess.DEVNULL)
    return [line for line in text.splitlines()
            if line == "src/main/resources/slimefun/items.json"
            or (line.startswith("src/main/resources/slimefun/addons/") and line.endswith(".json"))]


def load_items_at_ref(ref):
    out = {}
    for path in ref_files(ref):
        try:
            out.update(item_map(json.loads(git_text(ref, path))))
        except (subprocess.CalledProcessError, json.JSONDecodeError):
            pass
    return out


def load_items_worktree():
    out = {}
    for path in ref_files("HEAD"):
        full = os.path.join(ROOT, path)
        if not os.path.exists(full):
            continue
        try:
            with open(full, encoding="utf-8") as handle:
                out.update(item_map(json.load(handle)))
        except (OSError, json.JSONDecodeError):
            pass
    # Newly added addon files not present at HEAD also belong to the worktree audit.
    addon_dir = os.path.join(ROOT, "src/main/resources/slimefun/addons")
    if os.path.isdir(addon_dir):
        for name in os.listdir(addon_dir):
            path = os.path.join(addon_dir, name)
            rel = os.path.relpath(path, ROOT)
            if name.endswith(".json") and rel not in ref_files("HEAD"):
                try:
                    with open(path, encoding="utf-8") as handle:
                        out.update(item_map(json.load(handle)))
                except (OSError, json.JSONDecodeError):
                    pass
    return out


def json_at_ref(ref, path):
    return json.loads(git_text(ref, path))


def json_worktree(path):
    with open(os.path.join(ROOT, path), encoding="utf-8") as handle:
        return json.load(handle)


def compare_mapping(ref_map, current_map, label, issues):
    missing = sorted(key for key in ref_map if key not in current_map)
    changed = sorted(key for key in ref_map
                     if key in current_map and current_map[key] != ref_map[key])
    for key in missing:
        issues.append(f"{label}: missing allocation for {key}")
    for key in changed:
        issues.append(f"{label}: reassigned {key}: {ref_map[key]!r} -> {current_map[key]!r}")
    return len(ref_map), len(missing), len(changed)


def without_docs(mapping):
    return {key: value for key, value in mapping.items() if key != "_doc"}


def note_carriers_at_ref(ref):
    try:
        return without_docs(json_at_ref(ref, "tools/guitex/carrier_map.json"))
    except (subprocess.CalledProcessError, json.JSONDecodeError):
        pass
    try:
        source = git_text(ref, "src/main/java/com/slimefun/fabric/Carriers.java")
    except subprocess.CalledProcessError:
        return {}
    import re
    return {
        match.group(1): [match.group(2), int(match.group(3))]
        for match in re.finditer(
            r'Map\.entry\("([A-Z0-9_]+)",\s*new Carrier\("([a-z_]+)",\s*(\d+)\)\)',
            source)
    }


def optional_json_at_ref(ref, path):
    try:
        return json_at_ref(ref, path)
    except (subprocess.CalledProcessError, json.JSONDecodeError):
        return {}


def main():
    try:
        subprocess.check_output(["git", "rev-parse", "--verify", REF], cwd=ROOT,
                                stderr=subprocess.DEVNULL)
    except subprocess.CalledProcessError:
        print(f"main compatibility audit skipped: git ref {REF!r} is unavailable")
        return 0

    issues = []
    old_items = load_items_at_ref(REF)
    current_items = load_items_worktree()
    missing_items = sorted(key for key in old_items if key not in current_items)
    for key in missing_items:
        issues.append(f"items: missing legacy item id {key}")
    changed_bases = sorted(key for key, old in old_items.items()
                           if key in current_items
                           and old.get("base") != current_items[key].get("base"))
    for key in changed_bases:
        issues.append(f"items: changed vanilla base for {key}")
    changed_textures = sorted(key for key, old in old_items.items()
                              if key in current_items
                              and old.get("texture") != current_items[key].get("texture"))
    for key in changed_textures:
        issues.append(f"items: changed head texture for {key}")

    counts = [(len(old_items), len(missing_items),
               len(changed_bases) + len(changed_textures), "item ids/base+texture")]
    allocation_pairs = [
        ("model data", without_docs(json_at_ref(REF, "src/main/resources/slimefun/model_data.json")),
         without_docs(json_worktree("src/main/resources/slimefun/model_data.json"))),
        ("note carriers", note_carriers_at_ref(REF),
         without_docs(json_worktree("tools/guitex/carrier_map.json"))),
        ("mushroom carriers", without_docs(optional_json_at_ref(REF, "tools/guitex/mushroom_carrier_map.json")),
         without_docs(json_worktree("tools/guitex/mushroom_carrier_map.json"))),
    ]
    for label, old, current in allocation_pairs:
        total, missing, changed = compare_mapping(old, current, label, issues)
        counts.append((total, missing, changed, label))

    for total, missing, changed, label in counts:
        print(f"{label}: {total} legacy allocation(s), missing={missing}, changed={changed}")
    if issues:
        print("main compatibility audit FAILED:", file=sys.stderr)
        for issue in issues[:100]:
            print(" - " + issue, file=sys.stderr)
        if len(issues) > 100:
            print(f" - ... {len(issues) - 100} more", file=sys.stderr)
        return 1
    print("main compatibility audit clean")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
