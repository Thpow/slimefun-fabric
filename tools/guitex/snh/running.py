"""Powered=true '_on' casing variants (art direction 4.1, phase 2).

Every carrier gets a second model slimefun:block/<id>_on shown when the block
state has powered=true. The _on front is the machine's animated strip with the
identity panel driven harder (glow amplified, scanline brightened, faster
frametime); the model reuses the idle geometry with the front texture swapped.
"""
import json
import math
import os

from PIL import Image


def _boost(channel, gain):
    return min(255, int(channel * gain + 4))


def make_on_strip(idle_path):
    """Energize the idle animated strip: every pixel gains brightness in
    proportion to its saturation (grey hull barely changes, accent/glow
    pixels light up), plus a white-hot pass over the identity panel."""
    strip = Image.open(idle_path).convert("RGBA")
    frames = strip.height // 16
    out = Image.new("RGBA", strip.size)
    for y in range(strip.height):
        frame = y // 16
        # running machines breathe: later frames glow harder, so even a
        # paused animation reads as energized.
        pulse = 0.5 + 0.5 * math.sin(2 * math.pi * frame / max(frames, 1))
        in_panel = 3 <= (y % 16) <= 10
        for x in range(strip.width):
            in_panel_x = 4 <= x <= 11
            r, g, b, a = strip.getpixel((x, y))
            if a == 0:
                continue
            sat = max(r, g, b) - min(r, g, b)
            gain = 1.0 + 0.0025 * sat
            if in_panel and in_panel_x:
                # glow colored pixels harder than the grey panel backing so
                # the identity art stays readable instead of washing white
                gain += 0.10 + 0.10 * pulse + 0.0018 * sat
            out.putpixel((x, y), (_boost(r, gain), _boost(g, gain), _boost(b, gain), a))
    return out


def write_on_variants(out, machine_ids):
    texdir = os.path.join(out, "assets/slimefun/textures/block")
    modeldir = os.path.join(out, "assets/slimefun/models/block")
    count = 0
    for mid in machine_ids:
        sfid = mid.lower()
        idle_tex = os.path.join(texdir, "%s_front.png" % sfid)
        idle_model = os.path.join(modeldir, "%s.json" % sfid)
        if not os.path.exists(idle_tex) or not os.path.exists(idle_model):
            continue
        strip = make_on_strip(idle_tex)
        strip.save(os.path.join(texdir, "%s_front_on.png" % sfid))
        with open(os.path.join(texdir, "%s_front_on.png.mcmeta" % sfid), "w") as f:
            json.dump({"animation": {"frametime": 2, "interpolate": False}}, f)
        with open(idle_model) as f:
            model = json.load(f)
        for key, value in model.get("textures", {}).items():
            if value == "slimefun:block/%s_front" % sfid:
                model["textures"][key] = "slimefun:block/%s_front_on" % sfid
        # emissive panel: the front face of the base cube glows when running
        for element in model.get("elements", []):
            if element.get("from") == [0, 0, 0] and element.get("to") == [16, 16, 16]:
                element["light_emission"] = 7
        with open(os.path.join(modeldir, "%s_on.json" % sfid), "w") as f:
            json.dump(model, f, indent=1)
        count += 1
    return count


def powered_variants(carrier_map):
    """note_block blockstate entries for powered=true -> slimefun:block/<id>_on."""
    variants = {}
    for mid, (inst, note) in carrier_map.items():
        key = "instrument=%s,note=%d,powered=true" % (inst, note)
        variants[key] = {"model": "slimefun:block/%s_on" % mid.lower()}
    return variants
