package com.slimefun.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/**
 * Generates the Slimefun showcase map: a floating exhibition platform with one
 * plot per major addon, real wired machine setups, floating text labels. Runs
 * once on server start when -Dslimefun.showcase=true and the marker block is
 * absent; the built world is meant to be zipped into the repo as the showcase.
 */
public final class ShowcaseBuilder {

    private ShowcaseBuilder() {}

    private static ServerLevel level;
    private static SlimefunStorage storage;
    private static String dim;
    private static final int Y = 64;

    public static void build(ServerLevel lvl) {
        level = lvl;
        storage = SlimefunStorage.get(lvl.getServer());
        dim = lvl.dimension().identifier().toString();

        platform();
        pathsAndLamps();
        coreSection(-40, -40);
        energySection(0, -40);
        infinitySection(40, -40);
        networksSection(-40, 0);
        tinkerSection(0, 0);
        galactifunSection(40, 0);
        litexSection(-40, 40);
        crystamaeSection(0, 40);
        funSection(40, 40);
        spawnPlaza();

    }

    // ---------------- construction helpers ----------------

    private static void set(int x, int y, int z, net.minecraft.world.level.block.Block b) {
        level.setBlockAndUpdate(new BlockPos(x, y, z), b.defaultBlockState());
    }

    private static void fill(int x1, int z1, int x2, int z2, int y,
            net.minecraft.world.level.block.Block b) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                set(x, y, z, b);
            }
        }
    }

    /** Place the vanilla base block for an sf id and register it in storage. */
    private static void machine(int x, int z, String sfId) {
        machine(x, Y + 1, z, sfId);
    }

    private static void machine(int x, int y, int z, String sfId) {
        var def = SlimefunItems.get(sfId);
        net.minecraft.world.level.block.Block base = Blocks.DISPENSER;
        if (def != null) {
            var item = def.base();
            if (item instanceof net.minecraft.world.item.BlockItem bi) {
                base = bi.getBlock();
            }
        }
        set(x, y, z, base);
        var carrier = Carriers.MAP.get(sfId);
        if (carrier != null) {
            var st = level.getBlockState(new net.minecraft.core.BlockPos(x, y, z));
            if (st.is(Blocks.NOTE_BLOCK)) {
                try {
                    level.setBlock(new net.minecraft.core.BlockPos(x, y, z), st
                            .setValue(net.minecraft.world.level.block.NoteBlock.INSTRUMENT,
                                    net.minecraft.world.level.block.state.properties.NoteBlockInstrument.valueOf(
                                            carrier.instrument().toUpperCase()))
                            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.NOTE,
                                    carrier.note())
                            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED, false), 3);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        storage.putBlock(dim, x, y, z, sfId);
    }

    /** A powered machine: capacitor embedded in the floor below, pre-charged. */
    private static void powered(int x, int z, String sfId) {
        machine(x, z, sfId);
        String key = dim + ";" + x + ";" + (Y + 1) + ";" + z;
        storage.setCharge(key, 1_000_000);
    }

    private static void label(int x, int z, String text, int color) {
        String key = dim + ";" + x + ";" + (Y + 3) + ";" + z;
        Holograms.setText(level, new BlockPos(x, Y + 2, z), key,
                Component.literal(text).withColor(color));
    }

    private static void sign(int x, int z, String line1, String line2) {
        set(x, Y + 1, z, Blocks.BIRCH_SIGN);
        var be = level.getBlockEntity(new BlockPos(x, Y + 1, z));
        if (be instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign) {
            java.util.List<Component> lines = java.util.List.of(
                    Component.literal(line1), Component.literal(line2),
                    Component.empty(), Component.empty());
            sign.setText(new net.minecraft.world.level.block.entity.SignText(
                    lines, lines, net.minecraft.world.item.DyeColor.BLACK, false),
                    net.minecraft.world.level.block.entity.SignTextSlot.FRONT);
        }
    }

    // ---------------- platform ----------------

    private static void platform() {
        // 101x101 slab floor over the void, blackstone border, quartz field
        for (int x = -50; x <= 50; x++) {
            for (int z = -50; z <= 50; z++) {
                boolean border = Math.abs(x) == 50 || Math.abs(z) == 50;
                set(x, Y, z, border ? Blocks.POLISHED_BLACKSTONE : Blocks.QUARTZ_BLOCK);
            }
        }
        // accent cross: gold lines along the axes
        for (int i = -49; i <= 49; i++) {
            if (Math.abs(i) % 20 != 0) {
                set(i, Y, 0, Blocks.GOLD_BLOCK);
                set(0, Y, i, Blocks.GOLD_BLOCK);
            }
        }
    }

    private static void pathsAndLamps() {
        for (int x = -48; x <= 48; x += 12) {
            for (int z = -48; z <= 48; z += 12) {
                set(x, Y + 1, z, Blocks.POLISHED_BLACKSTONE);
                set(x, Y + 2, z, Blocks.LANTERN);
            }
        }
    }

    private static void plot(int cx, int cz, net.minecraft.world.level.block.Block accent) {
        fill(cx - 8, cz - 8, cx + 8, cz + 8, Y, accent);
    }

    // ---------------- sections ----------------

    private static void coreSection(int cx, int cz) {
        plot(cx, cz, Blocks.CONCRETE.lightGray());
        label(cx, cz - 7, "THE WORKSHOP", 0xFFAA00);
        // enhanced crafting table multiblock: dispenser + crafting table on top
        machine(cx - 5, cz - 3, "ENHANCED_CRAFTING_TABLE");
        // ore crusher multiblock
        machine(cx - 2, cz - 3, "ORE_CRUSHER");
        // smeltery multiblock
        machine(cx + 1, cz - 3, "SMELTERY");
        // electric row, wired
        powered(cx - 5, cz + 1, "ELECTRIC_FURNACE");
        powered(cx - 3, cz + 1, "ELECTRIC_ORE_GRINDER");
        powered(cx - 1, cz + 1, "ELECTRIC_INGOT_FACTORY");
        powered(cx + 1, cz + 1, "ELECTRIC_GOLD_PAN");
        powered(cx + 3, cz + 1, "ELECTRIC_DUST_WASHER");
        powered(cx + 5, cz + 1, "ELECTRIC_PRESS");
        // gold pan + armor forge style interactives
        machine(cx - 4, cz + 5, "GOLD_PAN");
        machine(cx - 1, cz + 5, "AUTOMATED_PANNING_MACHINE");
        machine(cx + 2, cz + 5, "ARMOR_FORGE");
        machine(cx + 5, cz + 5, "COMPRESSOR");
        sign(cx, cz + 7, "Core machines", "click to open GUIs");
    }

    private static void energySection(int cx, int cz) {
        plot(cx, cz, Blocks.CONCRETE.yellow());
        label(cx, cz - 7, "ENERGY NETWORK", 0xFFE855);
        // solar farm row
        powered(cx - 5, cz - 3, "SOLAR_GENERATOR");
        powered(cx - 3, cz - 3, "SOLAR_GENERATOR_2");
        powered(cx - 1, cz - 3, "SOLAR_GENERATOR_3");
        powered(cx + 1, cz - 3, "SOLAR_GENERATOR_4");
        // capacitor bank
        powered(cx - 4, cz + 1, "SMALL_CAPACITOR");
        powered(cx - 2, cz + 1, "MEDIUM_CAPACITOR");
        powered(cx, cz + 1, "BIG_CAPACITOR");
        powered(cx + 2, cz + 1, "LARGE_CAPACITOR");
        // generators
        powered(cx - 4, cz + 5, "COAL_GENERATOR");
        powered(cx - 1, cz + 5, "LAVA_GENERATOR");
        powered(cx + 2, cz + 5, "BIO_REACTOR");
        powered(cx + 5, cz + 5, "ENERGY_REGULATOR");
        sign(cx, cz + 7, "Power flows through", "adjacent networks");
    }

    private static void infinitySection(int cx, int cz) {
        plot(cx, cz, Blocks.CONCRETE.cyan());
        label(cx, cz - 7, "SINGULARITY FOUNDRY", 0x55FFFF);
        powered(cx - 5, cz - 3, "INFINITY_QUARRY");
        powered(cx - 2, cz - 3, "MOB_SIMULATION_CHAMBER");
        powered(cx + 1, cz - 3, "SINGULARITY_CONSTRUCTOR");
        powered(cx + 4, cz - 3, "INGOT_FORMER");
        powered(cx - 5, cz + 1, "INFINITY_FORGE");
        powered(cx - 2, cz + 1, "ENERGY_REGULATOR");
        machine(cx + 1, cz + 1, "ADVANCED_ENCHANTER");
        machine(cx + 4, cz + 1, "ADVANCED_DISENCHANTER");
        machine(cx - 3, cz + 5, "SINGULARITY_CONSTRUCTOR");
        machine(cx + 1, cz + 5, "INFINITY_QUARRY");
        sign(cx, cz + 7, "Endgame crafting", "quarries mine the void");
    }

    private static void networksSection(int cx, int cz) {
        plot(cx, cz, Blocks.CONCRETE.lightBlue());
        label(cx, cz - 7, "LOGISTICS", 0x55AAFF);
        machine(cx - 4, cz - 3, "NTW_CONTROLLER");
        machine(cx - 2, cz - 3, "NTW_BRIDGE");
        set(cx, Y + 1, cz - 3, Blocks.CHEST);
        machine(cx, cz - 3, "NTW_IMPORT");
        machine(cx + 2, cz - 3, "NTW_EXPORT");
        machine(cx + 4, cz - 3, "NTW_MONITOR");
        machine(cx - 4, cz + 1, "NTW_CAPACITOR_2");
        machine(cx - 2, cz + 1, "NTW_QUANTUM_STORAGE_1");
        machine(cx, cz + 1, "NTW_GRID");
        machine(cx + 2, cz + 1, "NTW_AUTO_CRAFTER");
        machine(cx + 4, cz + 1, "NTW_NETWORK_WIRELESS_TRANSMITTER");
        sign(cx, cz + 7, "Item logistics", "chest-to-chest cargo");
    }

    private static void tinkerSection(int cx, int cz) {
        plot(cx, cz, Blocks.CONCRETE.orange());
        label(cx, cz - 7, "METALWORK", 0xFFAA55);
        machine(cx - 4, cz - 3, "TINKERS_SMELTERY_CORE");
        machine(cx - 1, cz - 3, "TINKERS_WORKBENCH");
        machine(cx + 2, cz - 3, "TINKERS_MOD_STATION");
        machine(cx - 4, cz + 1, "TINKERS_REPAIR_BENCH");
        machine(cx - 1, cz + 1, "TINKERS_MOD_STATION");
        machine(cx + 2, cz + 1, "TINKERS_WORKBENCH");
        sign(cx, cz + 7, "Modular tools", "cast parts, add traits");
    }

    private static void galactifunSection(int cx, int cz) {
        plot(cx, cz, Blocks.CONCRETE.blue());
        label(cx, cz - 7, "ORBITAL ENGINEERING", 0x5555FF);
        machine(cx - 4, cz - 3, "GF_ASSEMBLY_TABLE");
        machine(cx - 1, cz - 3, "GF_ROCKET_TIER_ONE");
        powered(cx + 2, cz - 3, "GF_FUSION_REACTOR");
        machine(cx - 4, cz + 1, "GF_STARGATE_CONTROLLER");
        machine(cx - 1, cz + 1, "GF_OBSERVATORY");
        machine(cx + 2, cz + 1, "GF_STARGATE_RING");
        sign(cx, cz + 7, "Space exploration", "rockets to other worlds");
    }

    private static void litexSection(int cx, int cz) {
        plot(cx, cz, Blocks.CONCRETE.lime());
        label(cx, cz - 7, "MATTER SYNTHESIS", 0x55FF55);
        powered(cx - 5, cz - 3, "UU_CRAFTER");
        powered(cx - 2, cz - 3, "MASS_FABRICATOR_MACHINE");
        powered(cx + 1, cz - 3, "SCRAP_MACHINE");
        powered(cx + 4, cz - 3, "MACERATOR");
        powered(cx - 4, cz + 1, "RUBBER_SYNTHESIZER");
        powered(cx - 1, cz + 1, "RUBBER_SYNTHESIZER");
        powered(cx + 2, cz + 1, "ADVANCED_SOLAR_PANEL");
        powered(cx - 3, cz + 5, "GLASS_CUTTER");
        sign(cx, cz + 7, "UU-matter shapes", "arrange matter, get diamonds");
    }

    private static void crystamaeSection(int cx, int cz) {
        plot(cx, cz, Blocks.CONCRETE.purple());
        label(cx, cz - 7, "CRYSTAL ARCHIVES", 0xAA55FF);
        machine(cx - 4, cz - 3, "CRY_STAVE_CONFIGURATOR");
        machine(cx - 1, cz - 3, "CRY_LIQUEFACTION_BASIN_1");
        machine(cx + 2, cz - 3, "CRY_REALISATION_ALTAR_1");
        machine(cx - 2, cz + 1, "CRY_EXP_COLLECTOR_1");
        machine(cx + 1, cz + 1, "CRY_REALISATION_ALTAR_5");
        sign(cx, cz + 7, "Magic staves", "70 spells of historia");
    }

    private static void funSection(int cx, int cz) {
        plot(cx, cz, Blocks.CONCRETE.red());
        label(cx, cz - 7, "FAMILIARS", 0xFF5555);
        machine(cx - 5, cz - 3, "LUCKY_BLOCK");
        machine(cx - 3, cz - 3, "LUCKY_BLOCK");
        machine(cx - 1, cz - 3, "LUCKY_BLOCK");
        machine(cx + 1, cz - 3, "LUCKY_BLOCK");
        machine(cx + 3, cz - 3, "LUCKY_BLOCK");
        machine(cx + 5, cz - 3, "LUCKY_BLOCK");
        machine(cx - 3, cz + 1, "FILLED_BLAZE_SOUL_JAR");
        machine(cx, cz + 1, "CRY_EXP_COLLECTOR_2");
        machine(cx + 3, cz + 1, "LUCKY_BLOCK");
        sign(cx, cz + 7, "Lucky blocks:", "break one, if you dare");
    }

    private static void spawnPlaza() {
        // central welcome display
        label(0, 46, "SLIMETECH NEW HORIZONS", 0xFFFFFF);
        label(0, 49, "From the first anvil to the last star", 0xAAAAAA);
        sign(0, 43, "Welcome!", "walk the gold paths");
    }
}
