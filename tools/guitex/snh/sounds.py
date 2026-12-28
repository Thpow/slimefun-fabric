"""SNH audio identity (art direction: one universe, one soundscape). Writes
assets/slimefun/sounds.json — every cue is a *layered* composition of vanilla
sound events (type:event sublayers) pitched/volumed per discipline, so the
pack needs zero new audio files and vanilla clients without the pack simply
never hear the slimefun: keys.

Cue keys mirror horizons/sounds.json server-side; DataLint validates the
server half, validate_pack audits that every slimefun: cue key in the server
data has a pack entry.
"""

# discipline sonic identity: each run loop layers a base machine bed with a
# pitched discipline signature; craft completions are short confirmation
# flourishes in the same voice.
RUN_LAYERS = {
    "forge":   [("block.blastfurnace.fire_crackle", 0.9, 0.8), ("block.furnace.fire_crackle", 0.6, 1.0)],
    "grid":    [("block.beacon.ambient", 0.7, 1.2), ("block.note_block.bell", 0.3, 1.6)],
    "works":   [("block.grindstone.use", 0.5, 0.8), ("block.furnace.fire_crackle", 0.3, 0.7)],
    "route":   [("block.conduit.ambient", 0.6, 1.1), ("block.note_block.harp", 0.25, 1.4)],
    "verdant": [("block.respawn_anchor.ambient", 0.6, 1.0), ("block.amethyst_block.chime", 0.3, 0.9)],
    "arcana":  [("block.enchantment_table.use", 0.5, 0.8), ("block.amethyst_block.resonate", 0.35, 1.1)],
    "matter":  [("block.sculk.charge", 0.5, 0.7), ("block.conduit.ambient", 0.3, 0.6)],
    "arms":    [("block.grindstone.use", 0.6, 1.2), ("block.blastfurnace.fire_crackle", 0.25, 1.3)],
    "aether":  [("block.beacon.ambient", 0.6, 0.9), ("block.note_block.harp", 0.3, 0.7)],
    "dawn":    [("block.conduit.ambient", 0.65, 1.3), ("block.amethyst_block.chime", 0.25, 1.5)],
}

CRAFT_LAYERS = {
    "forge":   [("block.smithing_table.use", 0.8, 0.9), ("block.blastfurnace.fire_crackle", 0.4, 1.2)],
    "grid":    [("block.smithing_table.use", 0.8, 1.1), ("block.note_block.bell", 0.4, 1.8)],
    "works":   [("block.smithing_table.use", 0.8, 1.0), ("block.grindstone.use", 0.4, 1.2)],
    "route":   [("block.smithing_table.use", 0.8, 1.1), ("block.note_block.harp", 0.35, 1.6)],
    "verdant": [("block.smithing_table.use", 0.8, 1.0), ("block.amethyst_block.chime", 0.4, 1.1)],
    "arcana":  [("block.smithing_table.use", 0.8, 0.9), ("block.enchantment_table.use", 0.4, 1.0)],
    "matter":  [("block.smithing_table.use", 0.8, 0.8), ("block.sculk.charge", 0.35, 0.9)],
    "arms":    [("block.smithing_table.use", 0.8, 1.2), ("block.grindstone.use", 0.4, 1.4)],
    "aether":  [("block.smithing_table.use", 0.8, 1.0), ("block.note_block.harp", 0.35, 0.8)],
    "dawn":    [("block.smithing_table.use", 0.8, 1.2), ("block.amethyst_block.chime", 0.4, 1.6)],
}

SINGLETONS = {
    "seal.rite": [("block.amethyst_block.resonate", 0.8, 1.2), ("block.bell.resonate", 0.5, 0.9),
                   ("block.enchantment_table.use", 0.4, 0.7)],
    "megastructure.form": [("block.beacon.activate", 0.9, 1.0), ("block.end_portal.spawn", 0.35, 1.4),
                            ("block.bell.resonate", 0.4, 1.2)],
    "megastructure.collapse": [("block.beacon.power_select", 0.9, 0.7), ("block.portal.trigger", 0.4, 0.6),
                                ("block.bell.use", 0.3, 0.5)],
    "still.bell": [("block.bell.use", 0.9, 1.0), ("block.bell.resonate", 0.5, 1.0),
                    ("block.amethyst_block.chime", 0.3, 0.8)],
    "still.breath": [("block.amethyst_block.chime", 0.5, 0.8), ("block.conduit.ambient", 0.25, 0.5)],
    "genesis.tick": [("block.note_block.harp", 0.5, 1.6), ("block.amethyst_block.chime", 0.2, 2.0)],
}


def _entry(layers):
    return {
        "sounds": [
            {"name": "minecraft:%s" % event, "type": "event", "volume": volume, "pitch": pitch}
            for event, volume, pitch in layers
        ]
    }


def build_sounds():
    # a vanilla sound event is a single random pick from its sounds array, so
    # multi-entry compositions can never play simultaneously: layered cues are
    # emitted server-side as one event per layer, each resolving to a
    # single-entry sub-key `<key>.<n>`. the base key stays as the random-pick
    # form for any direct reference.
    doc = {}
    def add(key, layers):
        doc[key] = _entry(layers)
        if len(layers) > 1:
            for index, layer in enumerate(layers, start=1):
                doc["%s.%d" % (key, index)] = _entry([layer])
    for discipline, layers in RUN_LAYERS.items():
        add("machine.run.%s" % discipline, layers)
    for discipline, layers in CRAFT_LAYERS.items():
        add("craft.complete.%s" % discipline, layers)
    for key, layers in SINGLETONS.items():
        add(key, layers)
    return doc


def write_sounds(out):
    import json
    import os
    os.makedirs(out + "/assets/slimefun", exist_ok=True)
    doc = build_sounds()
    path = out + "/assets/slimefun/sounds.json"
    # merge over any pre-existing slimefun sounds.json entries instead of clobbering
    existing = {}
    if os.path.exists(path):
        with open(path) as f:
            existing = json.load(f)
    existing.update(doc)
    with open(path, "w") as f:
        json.dump(existing, f, indent=1)
    return len(doc)
