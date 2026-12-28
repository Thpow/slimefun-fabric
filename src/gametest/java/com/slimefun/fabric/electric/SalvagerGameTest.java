package com.slimefun.fabric.electric;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/** Behavioral coverage for Galactifun's relic salvage operation. */
public final class SalvagerGameTest {

    private static List<ItemStack> decode(CompoundTag state, String key) {
        return state.getListOrEmpty(key).stream()
                .map(tag -> Electric.decodeStack((CompoundTag) tag))
                .filter(stack -> !stack.isEmpty())
                .toList();
    }

    private static int count(List<ItemStack> stacks, String id) {
        int total = 0;
        for (ItemStack stack : stacks) {
            if (id.equals(SlimefunItems.idOf(stack))) {
                total += stack.getCount();
            }
        }
        return total;
    }

    @GameTest(maxTicks = 20)
    public void technologicalSalvagerAnalyzesRelicIntoBundle(GameTestHelper helper) {
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        String key = dim + ";11;300;11";
        var state = storage.machineState(key);
        Electric.insertIntoMachine(state, SlimefunItems.stack("GF_FALLEN_SATELLITE_RELIC"), 2);
        var cfg = Electric.machine("GF_TECHNOLOGICAL_SALVAGER");
        helper.assertTrue(cfg != null, "technological salvager machine config must load");

        helper.assertTrue(Electric.tickMachine(storage, level, key,
                "GF_TECHNOLOGICAL_SALVAGER", cfg), "a relic must start analysis");
        helper.assertTrue(state.contains("salvager_operation"),
                "starting analysis must store its randomized result bundle");
        helper.assertTrue(decode(state, "in").isEmpty(),
                "the relic must be consumed when analysis starts");
        helper.assertTrue(decode(state, "out").isEmpty(),
                "analysis must not produce output immediately");

        for (int i = 0; i < 239; i++) {
            Electric.tickMachine(storage, level, key, "GF_TECHNOLOGICAL_SALVAGER", cfg);
        }
        helper.assertTrue(decode(state, "out").isEmpty(),
                "the upstream 240-tick analysis must not finish early");
        Electric.tickMachine(storage, level, key, "GF_TECHNOLOGICAL_SALVAGER", cfg);

        var out = decode(state, "out");
        int heavy = count(out, "GF_HEAVY_DUTY_SHEET");
        int plates = count(out, "GF_SPACE_GRADE_PLATE");
        int boards = count(out, "BASIC_CIRCUIT_BOARD");
        helper.assertTrue(heavy >= 3 && heavy <= 4,
                "fallen satellites salvage 3-4 heavy duty sheets, got " + heavy);
        helper.assertTrue(plates >= 1 && plates <= 3,
                "fallen satellites salvage 1-3 space grade plates, got " + plates);
        helper.assertTrue(boards <= 2,
                "fallen satellites salvage at most 2 basic circuit boards, got " + boards);
        helper.assertTrue(!state.contains("salvager_operation"),
                "the operation must clear after its whole bundle is committed");
        helper.succeed();
    }

    @GameTest(maxTicks = 20)
    public void technologicalSalvagerCanProduceBasicCircuitBoards(GameTestHelper helper) {
        boolean sawBoards = false;
        for (int seed = 0; seed < 128; seed++) {
            var rolls = MachineSpecials.salvageRolls(
                    "GF_FALLEN_SATELLITE_RELIC", RandomSource.create(seed));
            int heavy = count(rolls, "GF_HEAVY_DUTY_SHEET");
            int plates = count(rolls, "GF_SPACE_GRADE_PLATE");
            int boards = count(rolls, "BASIC_CIRCUIT_BOARD");
            helper.assertTrue(heavy >= 3 && heavy <= 4,
                    "heavy duty sheet roll outside upstream range: " + heavy);
            helper.assertTrue(plates >= 1 && plates <= 3,
                    "space grade plate roll outside upstream range: " + plates);
            helper.assertTrue(boards <= 2,
                    "basic circuit board roll outside upstream range: " + boards);
            sawBoards |= boards > 0;
        }
        helper.assertTrue(sawBoards,
                "the fallen-satellite salvage table must actually produce basic circuit boards");
        helper.succeed();
    }
}
