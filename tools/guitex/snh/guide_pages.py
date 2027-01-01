"""Guide page assets (art direction 2.7 / J7).

  guide card item textures + models   SNH_GUIDE_CARD_DONE / _OPEN / _LOCKED
  age ribbon strip                    12 segments in tier body colours

The card is a 16x16 item sprite shown inside guide card wells; state is carried
by which item the server puts in the slot, not by the window texture. The age
ribbon is painted into the guide layout layer (row 4) by gui_frames and is
also emitted standalone for contact sheets.
"""
import json
import os

from PIL import Image, ImageDraw

from . import palette


def _hex(color):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))


def card(state):
    """16x16 guide card: paper face, state carried by border + lamp pixel.
    done=run lamp, open=idle lamp, locked=locked grey with a latch."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    paper = _hex(palette.PAPER)
    ink = _hex(palette.INK)
    lamp = _hex(palette.LAMPS[{"done": "run", "open": "idle", "locked": "locked"}[state]])
    face = paper if state != "locked" else palette.shade(paper, -70)
    edge = ink if state != "locked" else palette.shade(ink, 40)
    d.rectangle((1, 0, 14, 15), fill=face, outline=edge)
    # folded corner
    d.polygon([(14, 0), (10, 0), (14, 4)], fill=palette.shade(face, -25))
    # text lines
    for y in (4, 7, 10):
        d.line((3, y, 9, y), fill=palette.shade(face, -45))
    # state lamp bottom-right
    d.rectangle((11, 12, 13, 14), fill=lamp, outline=palette.shade(lamp, -60))
    if state == "locked":
        d.line((11, 10, 13, 10), fill=palette.shade(lamp, 20))
    return img


def age_ribbon(width=162, segment=13):
    """The 12-segment age ribbon: one segment per tier in tier body colour,
    separated by frame-colour gaps. Painted into guide layouts at row 4."""
    img = Image.new("RGBA", (width, 10), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for tier in range(12):
        x0 = 1 + tier * segment
        body = _hex(palette.TIERS[tier]["body"])
        frame = _hex(palette.TIERS[tier]["frame"])
        d.rectangle((x0, 1, x0 + segment - 2, 8), fill=body, outline=frame)
        glow = _hex(palette.TIERS[tier]["glow"])
        d.line((x0 + 1, 2, x0 + segment - 3, 2), fill=palette.shade(body, 25))
        d.point((x0 + 2, 6), fill=glow)
    return img


def write_guide_assets(out):
    count = 0
    tex = out + "/assets/slimefun/textures/item/guide"
    models = out + "/assets/slimefun/models/item/guide"
    items = out + "/assets/slimefun/items/guide"
    for sub in (tex, models, items):
        os.makedirs(sub, exist_ok=True)
    for state in ("done", "open", "locked"):
        card(state).save(tex + "/card_%s.png" % state)
        model = {"parent": "minecraft:item/generated",
                 "textures": {"layer0": "slimefun:item/guide/card_%s" % state}}
        with open(models + "/card_%s.json" % state, "w") as f:
            json.dump(model, f, indent=1)
        # item definition so item_model slimefun:guide/card_<state> resolves
        with open(items + "/card_%s.json" % state, "w") as f:
            json.dump({"model": {"type": "minecraft:model",
                                 "model": "slimefun:item/guide/card_%s" % state}}, f, indent=1)
        count += 1
    age_ribbon().save(out + "/assets/slimefun/textures/gui/age_ribbon.png")
    return count + 1
