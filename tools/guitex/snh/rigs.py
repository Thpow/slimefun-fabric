"""Bespoke rig shell models + textures (art direction 4.2 / 5.1 rigs.py).

A shell wraps a hero machine's carrier/head block in a thin frame so the
machine reads as tiered equipment instead of a bare head. Models are item
models (elements may extend past the block), shown through item displays
with item_model slimefun:rig/<name>; the holder item is paper server-side,
so pack-less clients see a small floating paper — ugly but harmless, and the
block itself stays the click/break target.

Texture layout: one 32x32 sheet per rig, four 16x16 zones:
  [0,0]  body material      [16,0]  frame/edge
  [0,16] accent             [16,16] glow (emissive-looking bright)
"""
import json
import os

from PIL import Image, ImageDraw

from . import palette

ZONE_UV = {
    "body": (0, 0),
    "frame": (16, 0),
    "accent": (0, 16),
    "glow": (16, 16),
}


def _hex(color):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5))


def rig_texture(body_hex, frame_hex, accent_hex, glow_hex):
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    zones = {"body": body_hex, "frame": frame_hex, "accent": accent_hex, "glow": glow_hex}
    for zone, (zx, zy) in ZONE_UV.items():
        base = _hex(zones[zone])
        d.rectangle((zx, zy, zx + 15, zy + 15), fill=base)
        # brushed-metal grain: alternating rows a few shades off
        for y in range(zy, zy + 16, 2):
            d.line((zx, y, zx + 15, y), fill=palette.shade(base, 6 if y % 4 else -6))
        # edge shading so small parts read as solids
        d.line((zx, zy, zx + 15, zy), fill=palette.shade(base, 28))
        d.line((zx, zy + 15, zx + 15, zy + 15), fill=palette.shade(base, -28))
    return img


def cube(x0, y0, z0, x1, y1, z1, zone, texture):
    """One model element with every face uv-mapped to a solid 16x16 zone.

    Minecraft model uv units span the whole texture in 0-16 regardless of
    resolution, so the 32x32 sheet's pixel offsets are halved: a 16x16 zone
    is 8 uv units wide."""
    ux, uy = ZONE_UV[zone]
    faces = {}
    for face, (u0, v0, u1, v1) in {
        "north": (x0, y0, x1, y1), "south": (x0, y0, x1, y1),
        "east": (z0, y0, z1, y1), "west": (z0, y0, z1, y1),
        "up": (x0, z0, x1, z1), "down": (x0, z0, x1, z1),
    }.items():
        faces[face] = {"texture": "#all", "uv": [ux / 2, uy / 2, ux / 2 + 8, uy / 2 + 8]}
    return {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": faces}


def frame_shell(accent_corners=True, seam_zone="accent"):
    """Open frame wrapping a 16px block: four corner posts, a base plate and a
    top rim, middle open so the machine block shows through."""
    elements = []
    for x in (0, 14):
        for z in (0, 14):
            elements.append(cube(x, 0, z, x + 2, 16, z + 2, "frame", None))
    elements.append(cube(2, 0, 2, 14, 1, 14, "body", None))      # base plate
    elements.append(cube(2, 15, 2, 14, 16, 14, "body", None))    # top rim plate
    # accent seams along the top rim edges
    for x0, z0, x1, z1 in ((2, 2, 14, 3), (2, 13, 14, 14), (2, 2, 3, 14), (13, 2, 14, 14)):
        elements.append(cube(x0, 14.5, z0, x1, 15.5, z1, seam_zone, None))
    # corner rivet caps
    if accent_corners:
        for x in (0, 14):
            for z in (0, 14):
                elements.append(cube(x, 15, z, x + 2, 17, z + 2, "glow", None))
    return elements


def ring_model(radius=7.0, thickness=1.0, zone="glow"):
    """Flat octagonal ring lying in the XZ plane (a status ring spinning above
    the machine). Centered on (8, 8, 8)."""
    import math
    elements = []
    cx, cz = 8.0, 8.0
    y0, y1 = 8 - thickness / 2, 8 + thickness / 2
    seglen = 2 * radius * math.sin(math.pi / 8)
    for i in range(8):
        ang = math.pi / 8 + i * math.pi / 4
        x = cx + radius * math.cos(ang)
        z = cz + radius * math.sin(ang)
        # approximate each octant edge as a thin box aligned to axes pairs;
        # 8 small cubes read as a ring at display scale
        elements.append(cube(x - thickness, y0, z - thickness,
                             x + thickness, y1, z + thickness, zone, None))
    return elements


def write_model(out, name, elements, texture_name):
    model = {
        "parent": "minecraft:block/block",
        "textures": {"all": "slimefun:block/rig/%s" % texture_name, "particle": "slimefun:block/rig/%s" % texture_name},
        "elements": elements,
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
        },
    }
    path = out + "/assets/slimefun/models/rig/%s.json" % name
    with open(path, "w") as f:
        json.dump(model, f, indent=1)
    with open(out + "/assets/slimefun/items/rig/%s.json" % name, "w") as f:
        json.dump({"model": {"type": "minecraft:model", "model": "slimefun:rig/%s" % name}}, f, indent=1)


def write_rigs(out):
    os.makedirs(out + "/assets/slimefun/textures/block/rig", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/models/rig", exist_ok=True)
    os.makedirs(out + "/assets/slimefun/items/rig", exist_ok=True)
    count = 0

    grid = palette.DISCIPLINES["grid"]["accent"]
    route = palette.DISCIPLINES["route"]["accent"]
    forge = palette.DISCIPLINES["forge"]["accent"]
    steel = palette.TIERS[2]["body"]
    steel_frame = palette.TIERS[2]["frame"]

    shells = {
        # ENERGY_REGULATOR: steel pedestal frame, grid-gold seams + glow caps
        "regulator_shell": (steel, steel_frame, grid, palette.TIERS[2]["glow"]),
        # CARGO_MANAGER: darker factory frame, route-blue seams
        "cargo_shell": (palette.TIERS[3]["body"], palette.TIERS[3]["frame"],
                        route, palette.TIERS[3]["glow"]),
        # HZ_CRUCIBLE_CONTROLLER: bronze/thornium frame, forge-orange seams
        "crucible_shell": (palette.TIERS[1]["body"], palette.TIERS[1]["frame"],
                           "#FF8C2B", palette.TIERS[1]["glow"]),
    }
    # post-Infinity megastructure controllers (spine tiers 3/4/6 -> art T8/T9/T11)
    shells.update({
        # HZ_UPLINK_CONTROLLER: Dyson swarm uplink, aether-silver frame
        "uplink_shell": (palette.TIERS[8]["body"], palette.TIERS[8]["frame"],
                         palette.DISCIPLINES["aether"]["accent"], palette.TIERS[8]["glow"]),
        # HZ_SYNCHROTRON_CONTROLLER: transuranic ring accelerator, matter violet
        "synchrotron_shell": (palette.TIERS[9]["body"], palette.TIERS[9]["frame"],
                              palette.DISCIPLINES["matter"]["accent"], palette.TIERS[9]["glow"]),
        # HZ_PENROSE_CONTROLLER: event-horizon engine, dawn-white seams
        "penrose_shell": (palette.TIERS[11]["body"], palette.TIERS[11]["frame"],
                          palette.DISCIPLINES["dawn"]["accent"], palette.TIERS[11]["glow"]),
    })
    # spine tiers 7-9 capstone controllers (art ladder saturated at T9-T11,
    # identity carried by the accent): genesis green, loom violet, omega white-gold
    shells.update({
        # HZ_WORLD_ENGINE: a world held in a frame — deep blue body, verdant seams
        "world_engine_shell": (palette.TIERS[9]["body"], palette.TIERS[9]["frame"],
                               palette.DISCIPLINES["verdant"]["accent"], palette.TIERS[9]["glow"]),
        # HZ_LOOM_CONTROLLER: starlight weaver — continuum silver, resonance-violet seams
        "loom_shell": (palette.TIERS[10]["body"], palette.TIERS[10]["frame"],
                       "#D7A6FF", palette.TIERS[10]["glow"]),
        # HZ_OMEGA_CONTROLLER: the last machine — horizon black, white-hot crown seams
        "omega_shell": (palette.TIERS[11]["body"], palette.TIERS[11]["frame"],
                        "#F2F6FF", palette.TIERS[11]["glow"]),
    })
    # logistics refresh: cargo + network nodes read as one universe —
    # route-blue for item logistics, aether-silver for networks. Both share
    # the connector-frame silhouette so a logistics line reads as piping.
    shells.update({
        # cargo connector: modest tech-tier frame, route-blue seams
        "cargo_connector_shell": (palette.TIERS[3]["body"], palette.TIERS[3]["frame"],
                                  route, palette.TIERS[3]["glow"]),
        # network connector: deep-space frame, aether-silver seams
        "network_connector_shell": (palette.TIERS[4]["body"], palette.TIERS[4]["frame"],
                                    palette.DISCIPLINES["aether"]["accent"],
                                    palette.TIERS[4]["glow"]),
    })
    for name, (body, frame, accent, glow) in shells.items():
        rig_texture(body, frame, accent, glow).save(
            out + "/assets/slimefun/textures/block/rig/%s.png" % name)
        write_model(out, name, frame_shell(), name)
        count += 1

    # shared spinning status ring, glow zone on the regulator texture
    write_model(out, "status_ring", ring_model(), "regulator_shell")
    count += 1

    # crucible heat ring in thornium
    write_model(out, "crucible_ring", ring_model(radius=6.0, zone="accent"), "crucible_shell")
    count += 1

    # controller rings in their own shell glow/accent zones
    write_model(out, "uplink_ring", ring_model(), "uplink_shell")
    write_model(out, "synchrotron_ring", ring_model(zone="accent"), "synchrotron_shell")
    write_model(out, "penrose_ring", ring_model(radius=6.0), "penrose_shell")
    write_model(out, "world_engine_ring", ring_model(radius=6.0, zone="accent"), "world_engine_shell")
    write_model(out, "loom_ring", ring_model(zone="accent"), "loom_shell")
    write_model(out, "omega_ring", ring_model(), "omega_shell")
    count += 6
    write_model(out, "cargo_connector_ring", ring_model(radius=6.0, zone="accent"),
                "cargo_connector_shell")
    write_model(out, "network_connector_ring", ring_model(zone="accent"),
                "network_connector_shell")
    count += 2
    return count


# --- sanctuary halos (still path spectacle pass) -------------------------
# Each consecrated sanctuary tier reads as a distinct surreal architecture:
# a wide slow outer halo in the tier's body hue, a tight fast inner halo in
# its glow, floating high above the core so the whole garden sits inside the
# ring. Palettes walk the ascension: sage -> tea amber -> lotus -> bronze ->
# mandala indigo -> void violet -> empty white-gold.
SANCTUARY_TIERS = {
    1: ("sage",    "#7E9E6E", "#5A704E", "#C8E8B0", "#EAF7DC"),
    2: ("tea",     "#A8804E", "#6E5638", "#E0B96E", "#F7E2B0"),
    3: ("lotus",   "#A87E92", "#6E5460", "#E8A8C8", "#FBE0F0"),
    4: ("bronze",  "#96804E", "#5E5238", "#D8C060", "#F8F0C0"),
    5: ("mandala", "#6E7E9E", "#485268", "#90A8E8", "#D8E4FC"),
    6: ("void",    "#6A6A9E", "#44446A", "#9E8EE8", "#DCD8FC"),
    7: ("empty",   "#9E9682", "#6A6456", "#F0E6CC", "#FFFFFF"),
}


def write_sanctuary_halos(out):
    """Tier halo textures + two ring models per tier (outer accent ring,
    inner glow ring). Returns the number of models written."""
    count = 0
    for tier, (name, body, frame, accent, glow) in SANCTUARY_TIERS.items():
        texname = "sanctuary_halo_t%d" % tier
        rig_texture(body, frame, accent, glow).save(
            out + "/assets/slimefun/textures/block/rig/%s.png" % texname)
        # outer ring: slow, accent zone — the architecture's silhouette
        write_model(out, "sanctuary_ring_t%d" % tier,
                    ring_model(radius=7.5, thickness=0.8, zone="accent"), texname)
        # inner ring: tight, glow zone — the lamp of the rank
        write_model(out, "sanctuary_inner_t%d" % tier,
                    ring_model(radius=4.5, thickness=0.6, zone="glow"), texname)
        count += 2
    return count


# --- multiblock sigils (classic multiblock dressing) ----------------------
# Legacy multiblocks are vanilla structures with no carrier art of their own;
# a small slow-spinning sigil ring in the machine's discipline accent floats
# over the dispenser core once the machine has been used, so a working
# smeltery or crafting table reads as part of the same universe. One sigil
# per discipline, shared by every machine of that discipline.
SIGIL_DISCIPLINES = ("works", "forge", "arcana", "arms", "verdant")


def write_multiblock_sigils(out):
    """Per-discipline sigil ring textures + models for multiblock dressing."""
    count = 0
    def shade_hex(hexstr, delta):
        return "#%02X%02X%02X" % palette.shade(_hex(hexstr), delta)

    for discipline in SIGIL_DISCIPLINES:
        spec = palette.DISCIPLINES[discipline]
        accent = spec["accent"]
        texname = "mb_sigil_%s" % discipline
        rig_texture(shade_hex(accent, -40), accent, accent, shade_hex(accent, 60)).save(
            out + "/assets/slimefun/textures/block/rig/%s.png" % texname)
        write_model(out, texname, ring_model(radius=5.0, thickness=0.7, zone="glow"), texname)
        count += 1
    return count
