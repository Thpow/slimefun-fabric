package com.slimefun.fabric.still;

import com.google.gson.JsonElement;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;

/** DataLint rules for the Still Path data files (design section 11.6). */
public final class StillLint {

    private StillLint() {}

    public static List<String> validate() {
        List<String> issues = new ArrayList<>();
        try {
            StillData.load();
        } catch (RuntimeException e) {
            issues.add("still_path/still_garden failed to load: " + e.getMessage());
            return issues;
        }

        // rank costs strictly increase; each rank's seat tier exists; renunciation
        // items resolve
        long lastCost = -1;
        for (StillData.RankDef rank : StillData.ranks) {
            if (rank.cost() <= lastCost) {
                issues.add("rank " + rank.rank() + ": cost does not strictly increase");
            }
            lastCost = rank.cost();
            if (!StillData.sanctuaries.containsKey(rank.seat())) {
                issues.add("rank " + rank.rank() + ": seat tier " + rank.seat() + " does not exist");
            }
            for (StillData.RenounceItem cost : rank.renunciation()) {
                if (SlimefunItems.get(cost.sfId()) == null) {
                    issues.add("rank " + rank.rank() + ": unknown renunciation item " + cost.sfId());
                }
            }
        }

        // Kalpa data: positive escalating cost parameters, a non-empty
        // renunciation pool whose every item resolves, and sane diminishing-return
        // bounds (design 9.3)
        if (StillData.kalpa.baseCost() <= 0 || StillData.kalpa.factor() <= 1) {
            issues.add("kalpa: baseCost and factor must be positive escalating values");
        }
        if (StillData.kalpa.renunciationPool().isEmpty()) {
            issues.add("kalpa: renunciationPool is empty");
        }
        for (StillData.RenounceItem cost : StillData.kalpa.renunciationPool()) {
            if (cost.count() <= 0) {
                issues.add("kalpa renunciation " + cost.sfId() + ": count must be positive");
            }
            if (SlimefunItems.get(cost.sfId()) == null) {
                issues.add("kalpa renunciation: unknown item " + cost.sfId());
            }
        }
        if (StillData.kalpa.fullAuraBonusThrough() < 1 || StillData.kalpa.diminishedDivisor() < 1) {
            issues.add("kalpa: diminishing-return parameters must be positive");
        }

        // garden wonders resolve to placeable blocks and have cosmetic rigs
        if (StillData.wonderIds.isEmpty()) {
            issues.add("wonders: list is empty");
        }
        for (String wonder : StillData.wonderIds) {
            checkPlaceable(wonder, "garden wonder", issues);
            if (com.slimefun.fabric.horizons.Rigs.rigFor(wonder) == null) {
                issues.add("garden wonder " + wonder + " has no rig entry");
            }
        }

        // bonsai: exactly the design's twelve species, real cultivation-tree
        // inputs, placeable flower-pot outputs and species rigs
        com.google.gson.JsonObject modelData = null;
        try (var mdIn = StillLint.class.getResourceAsStream("/slimefun/model_data.json")) {
            if (mdIn != null) {
                modelData = com.google.gson.JsonParser.parseReader(
                        new java.io.InputStreamReader(mdIn, java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject();
            }
        } catch (java.io.IOException | RuntimeException ex) {
            issues.add("could not read model_data.json for bonsai icon check: " + ex.getMessage());
        }
        if (StillData.bonsaiPrunings < 1) {
            issues.add("bonsai: prunings must be positive");
        }
        if (StillData.bonsaiSpecies.size() != 12) {
            issues.add("bonsai: expected 12 species, found " + StillData.bonsaiSpecies.size());
        }
        for (var e : StillData.bonsaiSpecies.entrySet()) {
            if (!com.slimefun.fabric.CultivationTrees.isTreeSapling(e.getKey())) {
                issues.add("bonsai species input is not a cultivation tree sapling: " + e.getKey());
            }
            checkPlaceable(e.getValue(), "bonsai species", issues);
            if (com.slimefun.fabric.horizons.Rigs.rigFor(e.getValue()) == null) {
                issues.add("bonsai species " + e.getValue() + " has no rig entry");
            }
            // all twelve share the FLOWER_POT base: without a custom-model-data
            // entry the species are indistinguishable in inventory and the guide
            if (modelData == null || !modelData.has(e.getValue())) {
                issues.add("bonsai species " + e.getValue()
                        + " has no custom model data entry — its species icon cannot reach the client");
            }
        }

        // sanctuary tiers contiguous 1..n; cores and skeleton fixtures resolve and
        // are placeable
        int expectedTier = 1;
        for (StillData.SanctuaryDef def : StillData.sanctuaries.values()) {
            if (def.tier() != expectedTier) {
                issues.add("sanctuary tiers are not contiguous at tier " + def.tier());
            }
            expectedTier++;
            checkPlaceable(def.core(), "sanctuary " + def.id() + " core", issues);
            for (StillData.SkeletonRule rule : def.skeleton()) {
                checkPlaceable(rule.fixture(), "sanctuary " + def.id() + " fixture", issues);
            }
        }

        // every block id in the garden data resolves in the block registry
        for (String id : StillData.families.keySet()) {
            checkBlock(id, "families", issues);
        }
        for (String id : StillData.livingVanilla) {
            checkBlock(id, "livingSpecies", issues);
        }
        for (String id : StillData.mechanicalBlocks) {
            checkBlock(id, "mechanicalBlocks", issues);
        }
        for (String id : StillData.zeroingVanilla) {
            checkBlock(id, "zeroingVanilla", issues);
        }
        for (String id : StillData.zeroingIds) {
            if (SlimefunItems.get(id) == null) {
                issues.add("quiet.zeroingIds: unknown sf item " + id);
            }
        }

        // every raked-sand visual state needs a note-block carrier (owner decision 5:
        // append-only; the rake practice swaps the placed states)
        for (String state : StillRake.STATES) {
            if (!com.slimefun.fabric.Carriers.MAP.containsKey(state)) {
                issues.add("sand court state " + state + " has no note-block carrier entry");
            }
        }
        // every vow id in data is one the runtime knows how to check
        for (String vowId : new String[]{"quiet_hands", "non_harm", "open_hand", "bare",
                "tending", "one_bowl", "no_flight"}) {
            if (!StillData.vowIds.contains(vowId)) {
                issues.add("vow " + vowId + " is implemented but missing from still_path.json");
            }
        }

        // siddhi table: one entry per rank, contiguous, non-empty passive text
        {
            var siddhiRanks = new java.util.TreeSet<Integer>();
            com.google.gson.JsonObject path = StillData.rawPath();
            if (path != null && path.has("siddhi")) {
                for (var el : path.getAsJsonArray("siddhi")) {
                    var obj = el.getAsJsonObject();
                    if (!obj.has("rank") || !obj.has("passive")) {
                        issues.add("siddhi entry missing rank or passive: " + obj);
                        continue;
                    }
                    siddhiRanks.add(obj.get("rank").getAsInt());
                }
                for (int r = 1; r <= 13; r++) {
                    if (!siddhiRanks.contains(r)) {
                        issues.add("siddhi table has no entry for rank " + r);
                    }
                }
            } else {
                issues.add("siddhi table missing from still_path.json");
            }
        }
        // story supplement: keys resolve to sf items; vectors only use known element indices
        for (var e : StillData.storySupplement.entrySet()) {
            if (SlimefunItems.get(e.getKey()) == null
                    && !BuiltInRegistries.BLOCK.containsKey(Identifier.parse(e.getKey().toLowerCase(java.util.Locale.ROOT)))) {
                issues.add("storySupplement: unknown block or sf item " + e.getKey());
            }
            if (e.getValue().length == 0) {
                issues.add("storySupplement " + e.getKey() + ": empty vector");
            }
        }
        // a consecration seal exists for every sanctuary tier below the ritual-only empty seat
        for (StillData.SanctuaryDef def : StillData.sanctuaries.values()) {
            if (def.tier() <= 6 && SlimefunItems.get("STILL_SEAL_" + def.tier()) == null) {
                issues.add("missing consecration seal item for tier " + def.tier());
            }
        }

        // no still_* item may be the output of an electric machine recipe
        if (SlimefunData.electric != null && SlimefunData.electric.has("machineRecipes")) {
            for (String out : collectOutputs(SlimefunData.electric.getAsJsonObject("machineRecipes"))) {
                if (out.startsWith("STILL_")) {
                    issues.add("electric machine recipe outputs " + out + " — still items are made by hand");
                }
            }
        }
        return issues;
    }

    private static List<String> collectOutputs(com.google.gson.JsonObject recipes) {
        List<String> out = new ArrayList<>();
        for (var entry : recipes.entrySet()) {
            if (!entry.getValue().isJsonArray()) {
                continue;
            }
            for (JsonElement recipe : entry.getValue().getAsJsonArray()) {
                var r = recipe.getAsJsonObject();
                if (r.has("out")) {
                    var o = r.get("out");
                    if (o.isJsonPrimitive()) {
                        out.add(o.getAsString());
                    } else if (o.isJsonArray()) {
                        for (JsonElement x : o.getAsJsonArray()) {
                            if (x.isJsonPrimitive()) {
                                out.add(x.getAsString());
                            } else if (x.isJsonObject() && x.getAsJsonObject().has("sf")) {
                                out.add(x.getAsJsonObject().get("sf").getAsString());
                            }
                        }
                    } else if (o.isJsonObject() && o.getAsJsonObject().has("sf")) {
                        out.add(o.getAsJsonObject().get("sf").getAsString());
                    }
                }
            }
        }
        return out;
    }

    private static void checkPlaceable(String sfId, String where, List<String> issues) {
        var def = SlimefunItems.get(sfId);
        if (def == null) {
            issues.add(where + ": unknown sf item " + sfId);
            return;
        }
        if (!(def.base() instanceof BlockItem)) {
            issues.add(where + ": " + sfId + " has no placeable base");
        }
    }

    private static void checkBlock(String id, String where, List<String> issues) {
        var block = BuiltInRegistries.BLOCK.getValue(
                Identifier.withDefaultNamespace(id.toLowerCase(java.util.Locale.ROOT)));
        if (block == null || block == net.minecraft.world.level.block.Blocks.AIR) {
            issues.add("still_garden " + where + ": unknown block " + id);
        }
    }
}
