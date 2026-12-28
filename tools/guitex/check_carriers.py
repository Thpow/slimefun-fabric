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
