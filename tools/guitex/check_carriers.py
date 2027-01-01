"""Check the embedded pack's note block carriers and vanilla item orientation."""
import json
import re
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
JAVA_MAP = ROOT / "src/main/java/com/slimefun/fabric/Carriers.java"
DATA = ROOT / "src/main/resources/slimefun"
PACK = ROOT / "resourcepack/Slimefun-ResourcePack.zip"


def check_vanilla_orientation(pack):
    shield, trident = (
        json.loads(pack.read(f"assets/minecraft/items/{item}.json"))["model"]["fallback"]
        for item in ("shield", "trident")
    )
    errors = [
        f"{item}: vanilla using_item fallback must scale by [1, -1, -1]"
        for item, model in (("shield", shield), ("trident", trident["fallback"]))
        if (model.get("property") != "minecraft:using_item"
                or model.get("transformation", {}).get("scale") != [1, -1, -1])
    ]
    if not any((case["when"] == "on_shelf"
                or isinstance(case["when"], list) and "on_shelf" in case["when"])
               and case["model"].get("model") == "minecraft:item/trident"
               for case in trident["cases"]):
        errors.append("trident: missing vanilla on_shelf model")
    if errors:
        raise SystemExit("\n".join(errors))
    print("Embedded pack vanilla shield/trident orientation: matched")


def main():
    carriers = re.findall(r'Map\.entry\("([A-Z0-9_]+)", new Carrier\("([a-z_]+)", (\d+)\)\)',
                          JAVA_MAP.read_text(encoding="utf-8"))
    if not carriers:
        raise SystemExit(f"No carrier entries found in {JAVA_MAP}")

    model_data = json.loads((DATA / "model_data.json").read_text(encoding="utf-8"))
    with ZipFile(PACK) as pack:
        files = set(pack.namelist())
        variants = json.loads(pack.read("assets/minecraft/blockstates/note_block.json"))["variants"]
        item_model = json.loads(pack.read("assets/minecraft/items/note_block.json"))["model"]
        check_vanilla_orientation(pack)

        states = set()
        mismatches = []
        for machine, instrument, note in carriers:
            state = f"instrument={instrument},note={note},powered=false"
            states.add(state)
            expected = f"slimefun:block/{machine.lower()}"
            actual = variants.get(state, {}).get("model")
            if actual != expected:
                mismatches.append(f"{state}: expected {expected}, got {actual}")
            elif f"assets/slimefun/models/block/{machine.lower()}.json" not in files:
                mismatches.append(f"{state}: model {expected} missing from pack")
            # powered=true running variant must map to the _on model, which
            # must exist in the pack along with its animated front strip
            on_state = f"instrument={instrument},note={note},powered=true"
            states.add(on_state)
            on_expected = f"slimefun:block/{machine.lower()}_on"
            on_actual = variants.get(on_state, {}).get("model")
            if on_actual != on_expected:
                mismatches.append(f"{on_state}: expected {on_expected}, got {on_actual}")
            elif f"assets/slimefun/models/block/{machine.lower()}_on.json" not in files:
                mismatches.append(f"{on_state}: model {on_expected} missing from pack")
            elif f"assets/slimefun/textures/block/{machine.lower()}_front_on.png" not in files:
                mismatches.append(f"{on_state}: running strip for {machine} missing from pack")

        # mushroom multipart carrier enumeration: each of the three types must be
        # a full 64-combination exact-match enumeration; allocated combinations
        # point at slimefun models that exist in the pack, the all-true default
        # state is never allocated, unallocated entries replicate vanilla
        faces = ["north", "east", "south", "west", "up", "down"]
        java_src = (ROOT / "src/main/java/com/slimefun/fabric/MushroomCarriers.java").read_text(encoding="utf-8")
        mush_entries = re.findall(r'Map\.entry\("([A-Z0-9_]+)", new Carrier\("(brown|red|stem)", (\d+)\)\)', java_src)
        allocated = {}
        for mid, mtype, mbits in mush_entries:
            allocated[(mtype, int(mbits))] = mid
            if int(mbits) > 62:
                mismatches.append(f"mushroom carrier {mid}: bits {mbits} is the vanilla default state")
        for mtype, block in (("brown", "brown_mushroom_block"), ("red", "red_mushroom_block"),
                             ("stem", "mushroom_stem")):
            bs_path = f"assets/minecraft/blockstates/{block}.json"
            if bs_path not in files:
                mismatches.append(f"{block}: enumerated blockstate missing from pack")
                continue
            mp = json.loads(pack.read(bs_path))["multipart"]
            if len(mp) != 64:
                mismatches.append(f"{block}: expected 64 exact combinations, got {len(mp)}")
                continue
            covered = set()
            for entry in mp:
                when = entry.get("when", {})
                if sorted(when) != sorted(faces):
                    mismatches.append(f"{block}: entry without exact 6-face condition {sorted(when)}")
                    continue
                bits = sum((1 << i) for i, f in enumerate(faces) if when[f] == "true")
                if bits in covered:
                    mismatches.append(f"{block}: combination {bits} covered twice")
                covered.add(bits)
                apply = entry["apply"]
                if (mtype, bits) in allocated:
                    mid = allocated[(mtype, bits)]
                    expected = f"slimefun:block/{mid.lower()}"
                    if not isinstance(apply, dict) or apply.get("model") != expected:
                        mismatches.append(f"{block} bits {bits}: expected {expected} for {mid}")
                    elif f"assets/slimefun/models/block/{mid.lower()}.json" not in files:
                        mismatches.append(f"{block} bits {bits}: model {expected} missing from pack")
                else:
                    replica = f"slimefun:block/mushroom/{mtype}_{bits}"
                    if not isinstance(apply, dict) or apply.get("model") != replica:
                        mismatches.append(f"{block} bits {bits}: unallocated combination must use {replica}")
                    elif f"assets/slimefun/models/block/mushroom/{mtype}_{bits}.json" not in files:
                        mismatches.append(f"{block} bits {bits}: replication model missing from pack")
            if covered != set(range(64)):
                mismatches.append(f"{block}: enumeration covers {len(covered)}/64 combinations")

        item_bases = {"brown": "brown_mushroom_block", "red": "red_mushroom_block",
                      "stem": "mushroom_stem"}
        for mid, mtype, _bits in mush_entries:
            base = item_bases[mtype]
            item_path = f"assets/minecraft/items/{base}.json"
            if item_path not in files:
                mismatches.append(f"{mid}: item dispatch {item_path} missing from pack")
                continue
            dispatch = json.loads(pack.read(item_path))["model"]
            expected_target = f"slimefun:block/{mid.lower()}"
            if dispatch.get("fallback", {}).get("model") != f"minecraft:block/{base}_inventory":
                mismatches.append(f"{mid}: {base} fallback must remain the vanilla inventory model")
            match = [entry for entry in dispatch.get("entries", [])
                     if entry.get("threshold") == model_data.get(mid)]
            if len(match) != 1 or match[0].get("model", {}).get("model") != expected_target:
                mismatches.append(f"{mid}: item dispatch must point at {expected_target}")

        # bonsai species icons: all twelve STILL_BONSAI_* items share the
        # FLOWER_POT base — each must carry custom model data, a flower_pot
        # item dispatch entry at that value pointing at the species icon,
        # and the generated icon model + texture must be in the pack
        stillpath = DATA / "addons/stillpath.json"
        if stillpath.exists():
            bonsai_items = json.loads(stillpath.read_text(encoding="utf-8")).get("items", {})
            bonsai_ids = sorted(k for k in bonsai_items if k.startswith("STILL_BONSAI_"))
            fp_path = "assets/minecraft/items/flower_pot.json"
            fp_dispatch = None
            if bonsai_ids:
                if fp_path not in files:
                    mismatches.append("flower_pot item dispatch missing from pack — bonsai icons unreachable")
                else:
                    fp_dispatch = json.loads(pack.read(fp_path))["model"]
            for bid in bonsai_ids:
                cmd = model_data.get(bid)
                if cmd is None:
                    mismatches.append(f"{bid}: no custom model data entry")
                    continue
                expected = f"slimefun:item/bonsai/{bid.lower()}"
                if fp_dispatch is not None:
                    match = [entry for entry in fp_dispatch.get("entries", [])
                             if entry.get("threshold") == cmd]
                    if len(match) != 1 or match[0].get("model", {}).get("model") != expected:
                        mismatches.append(f"{bid}: flower_pot dispatch must point at {expected}")
                if f"assets/slimefun/models/item/bonsai/{bid.lower()}.json" not in files:
                    mismatches.append(f"{bid}: icon model missing from pack")
                if f"assets/slimefun/textures/item/bonsai/{bid.lower()}.png" not in files:
                    mismatches.append(f"{bid}: icon texture missing from pack")
            print(f"Embedded pack bonsai icons: {len(bonsai_ids)} species checked")

    print(f"Embedded pack carriers: {len(carriers) - len(mismatches)}/{len(carriers)} matched")
    if mismatches:
        raise SystemExit("\n".join(mismatches[:5]))
    if extra_states := variants.keys() - states:
        raise SystemExit(f"Unexpected note block variant selectors: {sorted(extra_states)!r}")

    expected_thresholds = {model_data[machine] for machine, _, _ in carriers}
    actual_thresholds = [entry["threshold"] for entry in item_model["entries"]]
    if sorted(actual_thresholds) != sorted(expected_thresholds):
        raise SystemExit("Embedded note block item thresholds do not match the carrier model data")
    print(f"Embedded note block item dispatch: {len(actual_thresholds)} matched")


if __name__ == "__main__":
    main()
