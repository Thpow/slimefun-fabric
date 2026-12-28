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
