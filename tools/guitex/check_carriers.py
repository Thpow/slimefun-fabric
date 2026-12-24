"""Check that the embedded pack renders the runtime's note block carriers."""
import json
import re
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
JAVA_MAP = ROOT / "src/main/java/com/slimefun/fabric/Carriers.java"
DATA = ROOT / "src/main/resources/slimefun"
PACK = ROOT / "resourcepack/Slimefun-ResourcePack.zip"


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
