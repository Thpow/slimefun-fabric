"""Bespoke item sprites (moved verbatim from generate.py)."""
import json, os
from PIL import Image, ImageDraw
from .gui import bevel


def filled_flask():
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.polygon([(6, 4), (9, 4), (9, 7), (12, 9), (12, 12), (10, 14),
               (5, 14), (3, 12), (3, 9), (6, 7)], fill="#376974", outline="#172B34")
    d.polygon([(4, 10), (6, 9), (8, 10), (11, 9), (11, 12), (10, 13),
               (5, 13), (4, 12)], fill="#3CA951")
    d.line((4, 10, 6, 9, 8, 10, 11, 9), fill="#BCFA69")
    d.line((4, 9, 6, 7, 6, 5), fill="#C2FFF0")
    d.rectangle((6, 2, 9, 4), fill="#98552D", outline="#54332B")
    d.line((6, 2, 9, 2), fill="#DF9F59")
    d.point((7, 12), fill="#C1FF64")
    for x, y in ((3, 5), (12, 6), (13, 11)):
        d.line((x - 1, y, x + 1, y), fill="#80EAA3")
        d.line((x, y - 1, x, y + 1), fill="#80EAA3")
        d.point((x, y), fill="#E5FFB0")
    return img


def debug_fish():
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.polygon([(1, 4), (5, 6), (7, 5), (8, 3), (11, 4), (13, 5), (15, 7),
               (15, 9), (12, 11), (9, 11), (8, 13), (6, 11), (5, 10), (1, 12), (2, 8)],
              fill="#339FAC", outline="#132C48")
    d.line((5, 7, 7, 6, 10, 6, 12, 5), fill="#9FF9EE")
    d.line((5, 9, 7, 10, 11, 10, 13, 9), fill="#28738F")
    d.line((2, 5, 4, 7, 3, 8, 2, 11), fill="#F1AD56")
    d.line((6, 8, 8, 8, 8, 7, 10, 7), fill="#D4BD67")
    d.point((6, 8), fill="#FFEB94")
    d.point((9, 4), fill="#FFCB60")
    d.line((11, 7, 13, 7), fill="#FFD36C")
    d.line((12, 6, 12, 8), fill="#FFEBA0")
    d.point((12, 7), fill="#172238")
    return img


def smart_port():
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.polygon([(4, 1), (11, 1), (14, 4), (14, 12), (11, 14), (4, 14),
               (1, 12), (1, 4)], fill="#465869", outline="#151F2A")
    d.line((2, 5, 2, 4, 4, 2, 11, 2, 13, 4), fill="#B0C4CA")
    bevel(d, (3, 4, 12, 10), "#20323A", "#17252D", "#80919A")
    d.polygon([(5, 6), (8, 6), (8, 5), (10, 7), (8, 9), (8, 8), (5, 8)],
              fill="#86E7AD")
    d.line((4, 12, 11, 12), fill="#1E2A35")
    d.point((5, 12), fill="#97FA81")
    d.point((10, 12), fill="#FFD183")
    d.point((3, 11), fill="#97AAB1")
    d.point((12, 11), fill="#97AAB1")
    return img


def reinforced_cast(shape):
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.polygon([(3, 1), (12, 1), (14, 3), (14, 12), (12, 14), (3, 14),
               (1, 12), (1, 3)], fill="#362B49", outline="#171324")
    d.line((2, 11, 2, 4, 4, 2, 11, 2), fill="#7D65A2")
    d.line((4, 13, 11, 13, 13, 11, 13, 4), fill="#221A36")
    for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
        d.point((x, y), fill="#B892E8")
    d.polygon(shape, fill="#171126", outline="#9A68CF")
    return img


item_sprites = {
    "slimefun:item/filled_flask_of_knowledge": filled_flask(),
    "slimefun:item/debug_fish": debug_fish(),
    "slimefun:item/crafter_smart_port": smart_port(),
    "slimetinker:item/nugget_cast_reinforced_draconium": reinforced_cast(
        [(7, 5), (9, 6), (10, 8), (8, 10), (5, 9), (5, 7)]),
    "slimetinker:item/ingot_cast_reinforced_draconium": reinforced_cast(
        [(6, 5), (11, 5), (12, 7), (9, 10), (4, 10), (3, 8)]),
    "slimetinker:item/block_cast_reinforced_draconium": reinforced_cast(
        [(7, 3), (11, 5), (11, 10), (7, 12), (4, 10), (4, 5)]),
}



def write_item_sprites(out):
    for item_model, sprite in item_sprites.items():
        namespace, path = item_model.split(":")
        texture_file = f"{out}/assets/{namespace}/textures/{path}.png"
        model_file = f"{out}/assets/{namespace}/models/{path}.json"
        for file in (texture_file, model_file):
            os.makedirs(os.path.dirname(file), exist_ok=True)
        sprite.save(texture_file)
        with open(model_file, "w") as f:
            json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": item_model}}, f)
