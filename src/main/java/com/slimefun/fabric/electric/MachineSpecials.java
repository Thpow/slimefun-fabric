package com.slimefun.fabric.electric;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.gps.GeoResources;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.CropBlock;

/**
 * Electric machines whose behavior isn't a static recipe table: vanilla
 * furnace lookups, panning/washing tables, the Auto Drier list, enchantment
 * transfer machines, auto-crafters, oil pump, geo miner, crop accelerator.
 */
public final class MachineSpecials {

    private static final Map<String, ItemStack> DRIER = Map.ofEntries(
            Map.entry("ROTTEN_FLESH", new ItemStack(Items.LEATHER)),
            Map.entry("WET_SPONGE", new ItemStack(Items.SPONGE)),
            Map.entry("KELP", new ItemStack(Items.DRIED_KELP)),
            Map.entry("POTION", new ItemStack(Items.GLASS_BOTTLE)),
            Map.entry("SPLASH_POTION", new ItemStack(Items.GLASS_BOTTLE)),
            Map.entry("LINGERING_POTION", new ItemStack(Items.GLASS_BOTTLE)),
            Map.entry("WATER_BUCKET", new ItemStack(Items.BUCKET)),
            Map.entry("COOKED_BEEF", jerky("BEEF_JERKY")),
            Map.entry("COOKED_PORKCHOP", jerky("PORK_JERKY")),
            Map.entry("COOKED_CHICKEN", jerky("CHICKEN_JERKY")),
            Map.entry("COOKED_MUTTON", jerky("MUTTON_JERKY")),
            Map.entry("COOKED_RABBIT", jerky("RABBIT_JERKY")),
            Map.entry("COOKED_COD", jerky("FISH_JERKY")),
            Map.entry("COOKED_SALMON", jerky("FISH_JERKY")),
            Map.entry("MUD", new ItemStack(Items.CLAY)));

    private static ItemStack jerky(String id) {
        return SlimefunItems.get(id) != null ? SlimefunItems.stack(id) : ItemStack.EMPTY;
    }

    private static final String[] WASHER_DUSTS = {
        "IRON_DUST", "GOLD_DUST", "COPPER_DUST", "TIN_DUST", "SILVER_DUST",
        "ALUMINUM_DUST", "LEAD_DUST", "ZINC_DUST", "MAGNESIUM_DUST"
    };

    /**
     * One Slimefun tick of special-machine work. Returns true when work was
     * done this tick and energy should be consumed.
     */
    public static boolean tick(com.slimefun.fabric.SlimefunStorage storage, ServerLevel level, String pos, String id,
            Electric.MachineCfg cfg, CompoundTag state) {
        String kind = Electric.classOf(id);
        if (isCoreTimed(id)) {
            return tickCoreTimed(storage, level, pos, id, kind, cfg.speed(), state, true);
        }
        // systemic jam guard for untimed ops: timed ops roll themselves back via
        // runTimedTicks; direct cases (pumps, collectors, assemblers) historically
        // consumed inputs before discovering a full output — voiding the craft.
        // Snapshot both inventories; if any give() overflowed, restore exactly.
        ListTag inBeforeOp = state.getListOrEmpty("in").copy();
        ListTag outBeforeOp = state.getListOrEmpty("out").copy();
        GIVE_FAILED.set(Boolean.FALSE);
        boolean result = switch (kind) {
            case "ElectricFurnace" -> addonFurnace(level, state, cfg.speed());
            case "ElectricGoldPan" -> runUpstreamTimed(state,
                    hasInput(state, s -> s.is(Items.SOUL_SAND)) ? 4 : 3, cfg.speed(), () -> addonPan(state));
            case "ElectricDustWasher" -> runUpstreamTimed(state, 4, cfg.speed(), () -> dustWash(state, null));
            case "AutoEnchanter", "AutoDisenchanter" ->
                    addonEnchant(state, "AutoEnchanter".equals(kind), cfg.speed());
            case "AutoAnvil" -> runUpstreamTimed(state, 30, cfg.speed(), () -> autoAnvil(state, id.endsWith("_2") ? 25 : 10));
            case "GEOMiner" -> runTimedTicks(state, 14, () -> addonGeoMine(level, pos, state));
            case "AutoCrafter", "VanillaAutoCrafter", "EnhancedAutoCrafter",
                    "ArmorAutoCrafter" -> AutoCrafters.tick(storage, level, pos, id, state);
            case "ProduceCollector" -> produceReady(level, pos, state)
                    && runUpstreamTimed(state, 5, cfg.speed(), () -> produceCollect(level, pos, state));
            case "IronGolemAssembler" -> entityAssembler(level, pos, state,
                    new ItemStack(Items.CARVED_PUMPKIN), new ItemStack(Blocks.IRON_BLOCK, 4),
                    () -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                            .getValue(net.minecraft.resources.Identifier
                                    .withDefaultNamespace("iron_golem")));
            case "WitherAssembler" -> entityAssembler(level, pos, state,
                    new ItemStack(Items.WITHER_SKELETON_SKULL, 3), new ItemStack(Blocks.SOUL_SAND, 4),
                    () -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                            .getValue(net.minecraft.resources.Identifier
                                    .withDefaultNamespace("wither")));
            case "ChargingBench" -> chargeItems(state, cfg);
            case "GPSTransmitter" -> {
                state.putBoolean("powered", true);
                yield true;
            }
            case "CropGrowthAccelerator" -> grow(level, pos, id, state);
            case "GardenCloche" -> gardenCloche(level, state);
            case "FurnaceController" -> externalHeater(level, pos);
            case "FluidPump" -> fluidPump(level, pos, state);
            // ClayTech ElectricWaterPump: bucket input + water source in the block the
            // dispenser faces -> water bucket in 5s, consuming the source block (upstream
            // ElectricWaterPump: MachineRecipe(5, bucket -> water_bucket), drains facing
            // water to air, 26 energy 256 capacity).
            case "ClayWaterPump" -> clayWaterPumpReady(level, pos, state)
                    && runUpstreamTimed(state, 5, cfg.speed(), () -> clayWaterPump(level, pos, state));
            case "ExpCollector" -> expCollector(level, pos, state);
            case "TreeGrowthAccelerator" -> treeGrowth(level, pos, state);
            case "AnimalGrowthAccelerator" -> animalGrowth(level, pos, state);
            case "AutoBreeder" -> autoBreed(level, pos, state);
            case "KitchenPowered" -> kitchenPowered(state, id);
            case "AutoAncientAltar" -> autoAncientAltar(state);
            case "SmartFactory" -> smartFactory(state);
            case "KitchenCrafting" -> kitchenCraft(state, id);
            case "AutoBrewer" -> runUpstreamTimed(state, 30, cfg.speed(), () -> brew(level, state));
            // ClayTech cobblestone generator: no input, continuous cobblestone
            // production (upstream MachineRecipe(1, {}, {cobblestone}), energy 50 cap 256)
            case "ClayCobblestoneGenerator" -> runUpstreamTimed(state, 1, cfg.speed(),
                    () -> give(state, new ItemStack(Items.COBBLESTONE)));
            // SlimeChem NuclearFurnace: radioactive fuel items burn for N smelts (tiny uranium 3,
            // small 36, uranium 160, neptunium 320, plutonium 480, boosted 720 — upstream
            // NuclearFurnace fuels map), each machine tick smelts one input instantly per
            // vanilla furnace recipes. Deviation: radioactive-isotope fuels (radiation x10)
            // not yet included — isotope radiation data is not in the pack.
            case "NuclearFurnace" -> nuclearSmelt(level, state);
            // ClayTech ElectricCopier: writable+writable copies pages mode 1, written+writable
            // (either order) copies with generation copy-of-original mode 2; duration is
            // 4s per page (upstream ClayElectricCopier.tick).
            case "ClayElectricCopier" -> bookCopy(state);
            // DynaTech Orechid: every 10 machine ticks converts each of the 8 horizontal
            // neighbors whose material is registered (stone/netherrack/deepslate) into a
            // weighted-random ore (upstream Orechid.tick). Energy charged per conversion.
            case "Orechid" -> orechid(level, pos, state);
            // TranscEndence Quirp Oscillator: End-only, one random quirp per 5s
            // (upstream decrement cycle ~10 slimefun ticks), 25/25/25/25 default;
            // a polarizer in the input skews spin chances 40/40/10/10 (not consumed —
            // upstream uses a dedicated slot our menu-less abstraction lacks).
            case "QuirpOscillator" -> level.dimension() == net.minecraft.world.level.Level.END
                    && runTimedTicks(state, 10, () -> oscillate(state));
            // TranscEndence Zot Overloader: End-only, consumes quirps to charge a zot
            // (1 same-spin / 16 off-spin per point, 1000 points -> tier-2 zot).
            case "ZotOverloader" -> level.dimension() == net.minecraft.world.level.Level.END
                    && zotOverload(state);
            // Supreme MobTech Collector: 15s craft consuming one EMPTY_MOBTECH; requires
            // a living mob (bee/golem/zombie) within tier range 3/6/9 blocks and REMOVES
            // the mob at completion, producing the matching tier-0 SIMPLE card
            // (upstream MobTechCollector.isAnimalNearby -> n.remove()).
            case "MobTechCollector" -> mobTechCollect(level, pos, id, state);
            // DynaTech MaterialHive: 64-stack of a whitelisted material + bees ->
            // duplicates the material (1 per craft). Base 1800s minus each bee's speed
            // multiplier x its count; two matching full 64-stacks of one bee type fix the
            // time instead: bee 1500s / robotic 900s / advanced robotic 300s (upstream
            // MaterialHive.findNextRecipe). Per-material mineralized apiary variants
            // are not ported (deviation, see pack description).
            // ClayTech RocketFuelInjector: rocket + mixed fuel in inputs, 8s per cycle,
            // each cycle adds +5 fuel to the rocket's visible fuel lore up to max
            // (upstream RocketFuelInjector.tick: consume 1 MIXED_ROCKET_FUEL, MachineRecipe 8s).
            // Deviation: rocket is not hidden mid-cycle (upstream swaps in a bedrock placeholder).
            // ClayTech SpaceSuitOxygenInjector: spacesuit piece in inputs + a leaves
            // block directly above the machine, per cycle +5 oxygen to the visible
            // "Oxygen: X/Y" lore line (upstream SpaceSuitOxygenInjector.tick).
            case "ClayOxygenInjector" -> oxygenInject(level, pos, state);
            case "ClayFuelInjector" -> fuelInject(state);
            case "MaterialHive" -> materialHive(state);
            // LiteXpansion Recycler: consumes any one input item at start, 5s (10 progress
            // units at 2 machine ticks/s), produces 1 SCRAP (upstream Recycler.tick).
            case "Recycler" -> recycler(state);
            // LiteXpansion MassFabricator: consumes 1 SCRAP per progress tick (200 total,
            // upstream MassFabricator.PROGRESS_AMOUNT), produces 1 UU_MATTER.
            case "MassFabricator" -> massFabricate(state);
            // Galactifun SpaceSuitUpgrader: suit piece + upgrade item in the inputs ->
            // 5s craft consuming one upgrade, outputting the upgraded suit (upstream
            // SpaceSuitUpgrader.findNextRecipe; installUpgrade applies the visible-lore
            // upgrade line, rejects when the suit's upgrade slots are full).
            case "SpaceSuitUpgrader" -> runUpstreamTimed(state, 5, cfg.speed(), () -> suitUpgrade(state));
            // Galactifun OxygenFiller: refills a suit piece's visible oxygen lore by the
            // machine speed per tick while charged (upstream OxygenFiller.addOxygen);
            // full suits are pushed to the output. Upstream tick(): on oxygen-requiring
            // worlds the filler does not run unless a charged sealer covers it.
            case "OxygenFiller" -> oxygenFill(level, pos, state);
            // SlimefunWarfare IonExchangeSeparator: consumes monazite, outputs one
            // weighted-random rare-earth ingot. Upstream Operation.getTotalTicks() = 60*5*2
            // = 600 slimefun ticks (5 minutes); addProgress(1) per tick.
            case "IonExchangeSeparator" -> runTimedTicks(state, 600, () -> ionSeparate(state));
            case "SingularityConstructor" -> singularityConstruct(state, id);
            // InfinityExpansion MaterialGenerator.process: every slimefun tick pushes
            // speed items of the material into the output when they fit (energy cost
            // per tick); stalls with no work when full. Speed 1/4/64 by tier.
            case "MaterialGeneratorCobble1", "MaterialGeneratorCobble4", "MaterialGeneratorCobble64" ->
                    materialGenerate(state, new ItemStack(net.minecraft.world.level.block.Blocks.COBBLESTONE), cfg.speed());
            case "MaterialGeneratorObsidian" ->
                    materialGenerate(state, new ItemStack(net.minecraft.world.level.block.Blocks.OBSIDIAN), cfg.speed());
            // MiniBlocks upstream: reducer full block -> its miniblock head 1s, expander reverse.
            case "BlockReducer" -> runUpstreamTimed(state, 1, cfg.speed(), () -> miniReduce(state));
            case "BlockExpander" -> runUpstreamTimed(state, 1, cfg.speed(), () -> miniExpand(state));
            // FluffyMachines upstream: cobble/andesite/diorite/granite -> random washer dust, 4s.
            case "ElectricDustFabricator" -> runUpstreamTimed(state, 4, cfg.speed(), () -> dustFabricate(state));
            default -> false;
        };
        if (GIVE_FAILED.get()) {
            state.put("in", inBeforeOp);
            state.put("out", outBeforeOp);
            GIVE_FAILED.set(Boolean.FALSE);
        }
        return result;
    }

    static boolean isCoreTimed(String id) {
        return switch (id) {
            case "ELECTRIC_FURNACE", "ELECTRIC_FURNACE_2", "ELECTRIC_FURNACE_3",
                    "ELECTRIC_GOLD_PAN", "ELECTRIC_GOLD_PAN_2", "ELECTRIC_GOLD_PAN_3",
                    "ELECTRIC_DUST_WASHER", "ELECTRIC_DUST_WASHER_2", "ELECTRIC_DUST_WASHER_3",
                    "AUTO_DRIER", "AUTO_ENCHANTER", "AUTO_ENCHANTER_2", "AUTO_DISENCHANTER",
                    "AUTO_DISENCHANTER_2", "BOOK_BINDER", "AUTO_ANVIL", "AUTO_ANVIL_2",
                    "AUTO_BREWER", "OIL_PUMP", "GEO_MINER", "PRODUCE_COLLECTOR" -> true;
            default -> false;
        };
    }

    static boolean tickCoreTimed(com.slimefun.fabric.SlimefunStorage storage, ServerLevel level, String pos,
            String id, String kind, int speed, CompoundTag state, boolean powered) {
        speed = Math.max(1, speed);
        if (state.contains("special_operation")) {
            boolean debit = advanceCoreTimed(state, powered, "GEOMiner".equals(kind) ? speed : 1,
                    !"GEOMiner".equals(kind));
            if (debit || !state.contains("special_operation")) {
                storage.touchMachines();
            }
            return debit;
        }
        if (state.getIntOr("progress", 0) != 0 || state.getIntOr("progress_max", 0) != 0) {
            state.putInt("progress", 0);
            state.putInt("progress_max", 0);
            storage.touchMachines();
        }
        CompoundTag staged = new CompoundTag();
        staged.put("in", state.getListOrEmpty("in").copy());
        String resource = null;
        BlockPos at = null;
        int ticks;
        switch (kind) {
            case "ElectricFurnace" -> {
                smelt(level, staged);
                ticks = 8 / speed;
            }
            case "ElectricGoldPan" -> {
                if (!hasFreeOutput(state)) {
                    return false;
                }
                ticks = 2 * (pan(staged) / speed);
            }
            case "ElectricDustWasher" -> {
                dustWash(staged, state);
                ticks = 2 * (4 / speed);
            }
            case "AutoDrier" -> {
                drier(staged);
                ticks = 12 / speed;
            }
            case "AutoAnvil" -> {
                autoAnvil(staged, id.endsWith("_2") ? 25 : 10);
                ticks = 60;
            }
            case "AutoBrewer" -> {
                brew(level, staged);
                ticks = 60;
            }
            case "AutoEnchanter", "AutoDisenchanter" ->
                    ticks = prepareEnchant(staged, "AutoEnchanter".equals(kind), speed);
            case "BookBinder" -> ticks = prepareBookBind(staged, speed);
            case "ProduceCollector" -> {
                collectCoreProduce(level, Electric.blockPos(pos), staged);
                ticks = 10;
            }
            case "OilPump" -> {
                if (!hasInput(state, s -> s.is(Items.BUCKET)) || SlimefunItems.get("BUCKET_OF_OIL") == null) {
                    return false;
                }
                ItemStack oil = SlimefunItems.stack("BUCKET_OF_OIL");
                ListTag output = new ListTag();
                output.add(Electric.encodeStack(oil));
                if (prepareOutput(state, output) == null) {
                    return false;
                }
                at = Electric.blockPos(pos);
                if (GeoResources.supply(level, at, "oil") <= 0) {
                    returnEmptyBucket(storage, state);
                    return false;
                }
                take(staged, s -> s.is(Items.BUCKET), 1);
                give(staged, oil);
                resource = "oil";
                ticks = 52;
            }
            case "GEOMiner" -> {
                at = Electric.blockPos(pos);
                var result = GeoResources.nextMinable(level, at);
                if (result == null) {
                    return false;
                }
                resource = result.key();
                ItemStack output = geoStack(result);
                if (output.isEmpty()) {
                    return false;
                }
                give(staged, output);
                ticks = 14;
            }
            default -> throw new IllegalArgumentException(kind);
        }
        ListTag results = staged.getListOrEmpty("out");
        if (results.isEmpty() || prepareOutput(state, results) == null
                || (resource != null && !GeoResources.consume(level, at, resource, 1))) {
            return false;
        }
        CompoundTag operation = new CompoundTag();
        operation.put("results", results);
        operation.putInt("ticks", ticks);
        state.put("in", staged.getListOrEmpty("in"));
        state.put("special_operation", operation);
        state.putInt("progress", 0);
        state.putInt("progress_max", ticks);
        storage.touchMachines();
        return false;
    }

    private static boolean advanceCoreTimed(CompoundTag state, boolean powered, int speed, boolean chargeCompletion) {
        CompoundTag operation = state.getCompoundOrEmpty("special_operation");
        int target = operation.getIntOr("ticks", 0);
        int progress = state.getIntOr("progress", 0);
        if (progress < target) {
            if (!powered) {
                return false;
            }
            state.putInt("progress", Math.min(target, progress + speed));
            return true;
        }
        if (chargeCompletion && !powered) {
            return false;
        }
        ListTag output = prepareOutput(state, operation.getListOrEmpty("results"));
        if (output == null) {
            return chargeCompletion;
        }
        state.put("out", output);
        state.remove("special_operation");
        state.putInt("progress", 0);
        state.putInt("progress_max", 0);
        return chargeCompletion;
    }

    private static ListTag prepareOutput(CompoundTag state, ListTag results) {
        ListTag output = state.getListOrEmpty("out").copy();
        ItemStack[] slots = new ItemStack[6];
        for (int slot = 0; slot < slots.length; slot++) {
            slots[slot] = Electric.decodeStack(output.getCompoundOrEmpty(slot));
        }
        for (int i = 0; i < results.size(); i++) {
            ItemStack remaining = Electric.decodeStack(results.getCompoundOrEmpty(i));
            if (remaining.isEmpty()) {
                return null;
            }
            for (ItemStack current : slots) {
                if (remaining.isEmpty()) {
                    break;
                }
                if (!current.isEmpty() && ItemStack.isSameItemSameComponents(current, remaining)) {
                    int move = Math.min(remaining.getCount(), current.getMaxStackSize() - current.getCount());
                    if (move > 0) {
                        current.grow(move);
                        remaining.shrink(move);
                    }
                }
            }
            for (int slot = 0; slot < slots.length && !remaining.isEmpty(); slot++) {
                if (slots[slot].isEmpty()) {
                    slots[slot] = remaining.split(remaining.getMaxStackSize());
                }
            }
            if (!remaining.isEmpty()) {
                return null;
            }
        }
        for (int slot = 0; slot < slots.length; slot++) {
            if (!slots[slot].isEmpty()) {
                Electric.writeSlot(output, slot, slots[slot]);
            }
        }
        return output;
    }

    private static boolean hasFreeOutput(CompoundTag state) {
        ListTag out = state.getListOrEmpty("out");
        return out.size() < 6 || out.stream().limit(6)
                .anyMatch(tag -> Electric.decodeStack((CompoundTag) tag).isEmpty());
    }

    private static void returnEmptyBucket(com.slimefun.fabric.SlimefunStorage storage, CompoundTag state) {
        ListTag input = state.getListOrEmpty("in");
        for (int i = 0; i < input.size(); i++) {
            ItemStack bucket = Electric.decodeStack(input.getCompoundOrEmpty(i));
            if (!bucket.is(Items.BUCKET)) {
                continue;
            }
            ListTag results = new ListTag();
            results.add(Electric.encodeStack(bucket));
            ListTag output = prepareOutput(state, results);
            if (output != null) {
                input.set(i, new CompoundTag());
                state.put("in", input);
                state.put("out", output);
                storage.touchMachines();
            }
            return;
        }
    }

    // ---------------- action-driven machines ----------------

    /**
     * FluidPump: fluid directly below the machine; a bucket/bottle input is
     * filled and one fluid block is consumed (lava scans a vein, water removes
     * the source, bottles only drain 30% of the time). Energy per fill.
     */
    private static boolean fluidPump(ServerLevel level, String pos, CompoundTag state) {
        BlockPos p = Electric.blockPos(pos);
        BlockState below = level.getBlockState(p.below());
        boolean water = below.is(net.minecraft.world.level.block.Blocks.WATER)
                || below.is(net.minecraft.world.level.block.Blocks.BUBBLE_COLUMN);
        boolean lava = below.is(net.minecraft.world.level.block.Blocks.LAVA);
        if (!water && !lava) {
            return false;
        }
        // upstream findNextFluid validates a drainable source BEFORE any item is
        // consumed: water must be a source directly below; lava vein-scans up to
        // 42 connected blocks for a source. No source, no work, no consumption.
        BlockPos lavaSource = null;
        if (water) {
            if (!below.getFluidState().isSource()) {
                return false;
            }
        } else {
            lavaSource = findVeinSource(level, p.below(), below.getBlock());
            if (lavaSource == null) {
                return false;
            }
        }
        // bucket fill — upstream validates output space before consuming the
        // empty bucket: full-output pumps hold the fluid, never void the bucket
        {
            ItemStack filled = lava ? new ItemStack(Items.LAVA_BUCKET)
                    : new ItemStack(Items.WATER_BUCKET);
            if (canFit(state, filled) && !take(state, s -> s.is(Items.BUCKET), 1).isEmpty()) {
            give(state, filled);
            level.setBlock(water ? p.below() : lavaSource,
                    net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            return true;
            }
        }
        // bottle fill (water only) — same validate-first ordering as buckets:
        // a full output must not void the glass bottle or drain the source
        if (water) {
            ItemStack bottle = new ItemStack(Items.POTION);
            bottle.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                    net.minecraft.world.item.alchemy.PotionContents.EMPTY
                            .withPotion(net.minecraft.core.Holder.direct(
                                    net.minecraft.world.item.alchemy.Potions.WATER.value())));
            if (canFit(state, bottle) && !take(state, s -> s.is(Items.GLASS_BOTTLE), 1).isEmpty()) {
                give(state, bottle);
                // upstream: bottles drain the source only 30% of the time
                if (level.getRandom().nextInt(100) < 30) {
                    level.setBlock(p.below(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
                return true;
            }
        }
        return false;
    }

    /** Upstream FluidPump vein scan: breadth-first through connected blocks of the
     *  same fluid, up to 42 scanned, draining the furthest source found. */
    private static BlockPos findVeinSource(ServerLevel level, BlockPos first,
            net.minecraft.world.level.block.Block fluid) {
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        java.util.Deque<BlockPos> queue = new java.util.ArrayDeque<>();
        queue.add(first);
        seen.add(first);
        BlockPos last = null;
        while (!queue.isEmpty() && seen.size() < 42) {
            BlockPos pos = queue.poll();
            BlockState st = level.getBlockState(pos);
            if (st.getBlock() != fluid) {
                continue;
            }
            if (st.getFluidState().isSource()) {
                last = pos;
            }
            for (BlockPos n : new BlockPos[] {
                    pos.north(), pos.south(), pos.east(), pos.west(), pos.above(), pos.below()}) {
                if (seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        return last;
    }

    /** ExpCollector: absorbs one XP orb per tick, stores exp, produces filled flasks. */
    // ---- SmartFactory (fluffy upstream) ----
    private static final java.util.List<String> SMART_FACTORY_ITEMS = java.util.List.of(
            "BILLON_INGOT", "SOLDER_INGOT", "NICKEL_INGOT", "COBALT_INGOT", "DURALUMIN_INGOT",
            "BRONZE_INGOT", "BRASS_INGOT", "ALUMINUM_BRASS_INGOT", "STEEL_INGOT", "DAMASCUS_STEEL_INGOT",
            "ALUMINUM_BRONZE_INGOT", "CORINTHIAN_BRONZE_INGOT", "GILDED_IRON", "REDSTONE_ALLOY",
            "HARDENED_METAL_INGOT", "REINFORCED_ALLOY_INGOT", "FERROSILICON", "ELECTRO_MAGNET",
            "ELECTRIC_MOTOR", "HEATING_COIL", "SYNTHETIC_EMERALD", "GOLD_4K", "GOLD_6K", "GOLD_8K",
            "GOLD_10K", "GOLD_12K", "GOLD_14K", "GOLD_16K", "GOLD_18K", "GOLD_20K", "GOLD_22K", "GOLD_24K");
    private static final int SMART_FACTORY_TICKS = 10; // upstream PROCESS_TIME_TICKS
    private static java.util.Map<String, java.util.List<java.util.Map<String, Integer>>> smartRecipes;

    /** Recipe keys are "sf:ID" or "mc:MATERIAL". Reduction follows upstream exactly:
     *  recursively decompose ingredient recipes until hitting dusts or vanilla items;
     *  iron ingot becomes iron dust, quartz block 4 quartz, redstone block 9 redstone. */
    private static java.util.Map<String, java.util.List<java.util.Map<String, Integer>>> smartRecipes() {
        if (smartRecipes != null) {
            return smartRecipes;
        }
        smartRecipes = new java.util.HashMap<>();
        for (String item : SMART_FACTORY_ITEMS) {
            java.util.Map<String, Integer> raw = new java.util.HashMap<>();
            reduceInto(item, 1, raw, new java.util.HashSet<>());
            java.util.List<java.util.Map<String, Integer>> variations = new java.util.ArrayList<>();
            variations.add(raw);
            // upstream magma alternative: for electro magnet/motor/heating coil,
            // netherrack x16 collapses to 1 magma block
            if (item.equals("ELECTRO_MAGNET") || item.equals("ELECTRIC_MOTOR") || item.equals("HEATING_COIL")) {
                Integer netherrack = raw.get("mc:NETHERRACK");
                if (netherrack != null && netherrack % 16 == 0) {
                    java.util.Map<String, Integer> alt = new java.util.HashMap<>(raw);
                    alt.remove("mc:NETHERRACK");
                    alt.put("mc:MAGMA_BLOCK", netherrack / 16);
                    variations.add(alt);
                }
            }
            smartRecipes.put(item, variations);
        }
        return smartRecipes;
    }

    private static void reduceInto(String sfId, int amount, java.util.Map<String, Integer> out,
            java.util.Set<String> visiting) {
        if (!visiting.add(sfId)) {
            out.merge("sf:" + sfId, amount, Integer::sum);
            return;
        }
        var recipe = com.slimefun.fabric.crafting.SlimefunRecipes.firstRecipeOf(sfId);
        if (recipe == null || sfId.endsWith("_DUST")) {
            out.merge("sf:" + sfId, amount, Integer::sum);
            visiting.remove(sfId);
            return;
        }
        for (var ing : recipe) {
            if (ing == null) {
                continue;
            }
            int amt = ing.count() * amount;
            if (ing.sfId() != null) {
                if (ing.sfId().endsWith("_DUST") || com.slimefun.fabric.crafting.SlimefunRecipes.firstRecipeOf(ing.sfId()) == null) {
                    out.merge("sf:" + ing.sfId(), amt, Integer::sum);
                } else {
                    reduceInto(ing.sfId(), amt, out, visiting);
                }
            } else if (ing.item() != null) {
                String mat = net.minecraft.core.registries.BuiltInRegistries.ITEM
                        .getKey(ing.item()).getPath().toUpperCase();
                // upstream special cases
                if ("IRON_INGOT".equals(mat)) {
                    out.merge("sf:IRON_DUST", amt, Integer::sum);
                } else if ("QUARTZ_BLOCK".equals(mat)) {
                    out.merge("mc:QUARTZ", amt * 4, Integer::sum);
                } else if ("REDSTONE_BLOCK".equals(mat)) {
                    out.merge("mc:REDSTONE", amt * 9, Integer::sum);
                } else {
                    out.merge("mc:" + mat, amt, Integer::sum);
                }
            }
        }
        visiting.remove(sfId);
    }

    /** Upstream SmartFactory tick: 10 ticks per craft; misc inputs keep 1 template
     *  item per slot, coal is fully consumed; recipe id stored in state["recipe"]. */
    private static boolean smartFactory(CompoundTag state) {
        String target = state.getStringOr("recipe", "");
        if (target.isEmpty() || !SMART_FACTORY_ITEMS.contains(target)) {
            return false;
        }
        ItemStack result = com.slimefun.fabric.SlimefunItems.stack(target);
        if (result.isEmpty() || !canFit(state, result)) {
            return false;
        }
        int progress = state.getIntOr("progress", 0);
        ListTag inv = state.getListOrEmpty("in");
        // build slot list of decoded inputs once
        java.util.List<ItemStack> slots = new java.util.ArrayList<>();
        for (int i = 0; i < inv.size(); i++) {
            slots.add(Electric.decodeStack(inv.getCompoundOrEmpty(i)));
        }
        // match any variation
        java.util.Map<Integer, Integer> consumption = null;
        outer:
        for (var variation : smartRecipes().get(target)) {
            java.util.Map<Integer, Integer> consume = new java.util.HashMap<>();
            boolean[] used = new boolean[slots.size()];
            for (var e : variation.entrySet()) {
                boolean found = false;
                for (int i = 0; i < slots.size(); i++) {
                    if (used[i]) {
                        continue;
                    }
                    ItemStack st = slots.get(i);
                    if (st.isEmpty()) {
                        continue;
                    }
                    if (!smartMatches(e.getKey(), st)) {
                        continue;
                    }
                    // upstream: misc slots must keep 1 template item; coal is exempt
                    boolean coal = st.is(Items.COAL) || st.is(Items.CHARCOAL);
                    int need = e.getValue();
                    int available = st.getCount() - (coal ? 0 : 1);
                    if (available < need) {
                        continue;
                    }
                    consume.put(i, need);
                    used[i] = true;
                    found = true;
                    break;
                }
                if (!found) {
                    consumption = null;
                    continue outer;
                }
            }
            consumption = consume;
            break;
        }
        if (consumption == null) {
            if (progress != 0) {
                state.putInt("progress", 0);
            }
            return false;
        }
        if (progress + 1 < SMART_FACTORY_TICKS) {
            state.putInt("progress", progress + 1);
            return true; // consumes energy while processing (upstream)
        }
        // final tick: consume and produce
        for (var e : consumption.entrySet()) {
            ItemStack st = slots.get(e.getKey());
            st.shrink(e.getValue());
            write(inv, e.getKey(), st, state, "in");
        }
        state.putInt("progress", 0);
        give(state, result);
        return true;
    }

    private static boolean smartMatches(String key, ItemStack st) {
        if (key.startsWith("sf:")) {
            return key.substring(3).equals(com.slimefun.fabric.SlimefunItems.idOf(st));
        }
        return key.substring(3).equals(st.getItem().builtInRegistryHolder().key().identifier().getPath().toUpperCase());
    }

    /** Recipe-selection click hook (upstream sneak+click with the target item). */
    public static net.minecraft.world.InteractionResult smartFactorySelect(
            net.minecraft.world.entity.player.Player player, String pos, CompoundTag state) {
        ItemStack held = player.getMainHandItem();
        String heldId = com.slimefun.fabric.SlimefunItems.idOf(held);
        if (heldId != null && SMART_FACTORY_ITEMS.contains(heldId)) {
            state.putString("recipe", heldId);
            state.putInt("progress", 0);
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Smart Factory recipe: " + heldId));
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
        return net.minecraft.world.InteractionResult.PASS;
    }

    /** FluffyMachines AutoAncientAltar (upstream): 9 inputs — slots 0-7 are the
     *  pedestal ring in order, slot 8 the catalyst; matches ANCIENT_ALTAR recipes
     *  rotationally like the ritual. Upstream refuses to eat the last item of a
     *  stackable input in continuous mode (no craft-once GUI in the port). */
    private static boolean autoAncientAltar(CompoundTag state) {
        ListTag inv = state.getListOrEmpty("in");
        if (inv.size() < 9) {
            return false;
        }
        java.util.List<ItemStack> ring = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {
            ItemStack st = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (st.isEmpty()) {
                return false;
            }
            if (st.getCount() == 1 && st.getMaxStackSize() != 1) {
                return false;
            }
            ring.add(st.copyWithCount(1));
        }
        ItemStack catalyst = Electric.decodeStack(inv.getCompoundOrEmpty(8));
        if (catalyst.isEmpty()) {
            return false;
        }
        var recipe = com.slimefun.fabric.crafting.AncientAltar.matchAltar(
                catalyst.copyWithCount(1), ring);
        if (recipe == null) {
            return false;
        }
        ItemStack result = recipe.out().stack();
        if (result.isEmpty() || !canFit(state, result)) {
            return false;
        }
        for (int i = 0; i < 9; i++) {
            ItemStack st = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            st.shrink(1);
            write(inv, i, st, state, "in");
        }
        give(state, result);
        return true;
    }

    private static boolean expCollector(ServerLevel level, String pos, CompoundTag state) {
        BlockPos p = Electric.blockPos(pos);
        // Drain stored exp into FILLED_FLASK_OF_KNOWLEDGE (10 points per flask).
        int stored = state.getIntOr("stored_exp", 0);
        while (stored >= 10) {
            ItemStack flask = SlimefunItems.get("FILLED_FLASK_OF_KNOWLEDGE") != null
                    ? SlimefunItems.stack("FILLED_FLASK_OF_KNOWLEDGE") : ItemStack.EMPTY;
            if (flask.isEmpty()) {
                break;
            }
            // upstream produceFlasks: only convert while the output can hold the
            // flask — otherwise the machine holds the charge (no voiding)
            if (!canFit(state, flask)) {
                break;
            }
            give(state, flask);
            stored -= 10;
        }
        state.putInt("stored_exp", stored);
        // Absorb one orb per tick (energy charged via acted=true).
        for (net.minecraft.world.entity.ExperienceOrb orb : level.getEntitiesOfClass(
                net.minecraft.world.entity.ExperienceOrb.class, new AABB(p).inflate(4.0))) {
            state.putInt("stored_exp", state.getIntOr("stored_exp", 0) + orb.getValue());
            orb.discard();
            return true;
        }
        return false;
    }

    /** TreeGrowthAccelerator: fertilizer input bonemeals saplings within radius 9. */
    private static boolean treeGrowth(ServerLevel level, String pos, CompoundTag state) {
        BlockPos center = Electric.blockPos(pos);
        for (BlockPos p : BlockPos.betweenClosed(
                center.offset(-9, 0, -9), center.offset(9, 0, 9))) {
            BlockState s = level.getBlockState(p);
            if (!(s.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock bmb)
                    || !s.is(net.minecraft.tags.BlockTags.SAPLINGS)
                    || !bmb.isValidBonemealTarget(level, p, s,
                            net.minecraft.world.level.block.BonemealSource.MOB)) {
                continue;
            }
            if (take(state, MachineSpecials::isFertilizer, 1).isEmpty()) {
                return false;
            }
            bmb.performBonemeal(level, level.getRandom(), p, s,
                    net.minecraft.world.level.block.BonemealSource.MOB);
            level.levelEvent(2005, p, 0);
            return true;
        }
        return false;
    }

    private static boolean isFertilizer(ItemStack s) {
        String id = SlimefunItems.idOf(s);
        return id != null && (id.equals("FERTILIZER") || id.startsWith("FERTILIZER_"));
    }

    private static boolean isOrganicFood(ItemStack s) {
        String id = SlimefunItems.idOf(s);
        return id != null && (id.equals("ORGANIC_FOOD") || id.startsWith("ORGANIC_FOOD_"));
    }

    /** AnimalGrowthAccelerator: OrganicFood input ages baby animals +2000 within radius 3. */
    private static boolean animalGrowth(ServerLevel level, String pos, CompoundTag state) {
        BlockPos p = Electric.blockPos(pos);
        for (net.minecraft.world.entity.AgeableMob mob : level.getEntitiesOfClass(
                net.minecraft.world.entity.AgeableMob.class, new AABB(p).inflate(3.0))) {
            if (!mob.isBaby()) {
                continue;
            }
            if (take(state, MachineSpecials::isOrganicFood, 1).isEmpty()) {
                return false;
            }
            mob.setAge(Math.min(0, mob.getAge() + 2000));
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                    mob.getX(), mob.getEyeY(), mob.getZ(), 8, 0.2, 0.2, 0.2, 0.0);
            return true;
        }
        return false;
    }

    /** AutoBrewer: potion + ingredient -> brewed potion via the 26.3 brewing recipe type. */
    private static void brew(ServerLevel level, CompoundTag state) {
        List<ItemStack> ins = inputs(state);
        if (ins.size() < 2) {
            return;
        }
        ItemStack a = ins.get(0);
        ItemStack b = ins.get(1);
        boolean aPotion = a.is(Items.POTION) || a.is(Items.SPLASH_POTION)
                || a.is(Items.LINGERING_POTION);
        boolean bPotion = b.is(Items.POTION) || b.is(Items.SPLASH_POTION)
                || b.is(Items.LINGERING_POTION);
        if (aPotion == bPotion) {
            return; // need exactly one potion + one ingredient
        }
        ItemStack potion = aPotion ? a : b;
        ItemStack ingredient = aPotion ? b : a;
        if (SlimefunItems.idOf(ingredient) != null
                || !ingredient.getComponentsPatch().isEmpty()) {
            return; // meta-tagged reagents are rejected
        }
        var found = level.getServer().getRecipeManager().getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.BREWING,
                new net.minecraft.world.item.crafting.BrewingInput(potion, ingredient), level);
        if (found.isEmpty()) {
            return;
        }
        ItemStack result = found.get().value().assemble(
                new net.minecraft.world.item.crafting.BrewingInput(potion, ingredient));
        ItemStack t1 = take(state, s -> s == potion || ItemStack.isSameItemSameComponents(s, potion), 1);
        ItemStack t2 = take(state, s -> s == ingredient || ItemStack.isSameItemSameComponents(s, ingredient), 1);
        if (!t1.isEmpty() && !t2.isEmpty()) {
            give(state, result);
        }
    }

    // ---------------- generic timed operation ----------------

    /** Runs {@code op} once {@code seconds} Slimefun ticks of progress have accumulated. */
    /** @param ticks machine ticks (0.5s each) — upstream registerRecipe/MachineRecipe
     *  times are slimefun-tick counts, NOT wall seconds; pass them raw. */
    /** Exact upstream AContainer timing: MachineRecipe(c/speed seconds) — constructor
     *  doubles seconds into slimefun-tick targets, progress advances speed per slimefun
     *  tick. Pass the upstream SECONDS constant c (furnace 4, gold pan 3/4, anvil 30...). */
    private static boolean runUpstreamTimed(CompoundTag state, int c, int speed, Runnable op) {
        int target = 2 * (c / Math.max(1, speed));
        if (target <= 0) {
            // upstream gold pan at speed 10: 3/10 = 0 seconds -> instant every tick
            op.run();
            return true;
        }
        return runTimedTicks(state, target, Math.max(1, speed), op);
    }

    private static boolean runTimedTicks(CompoundTag state, int ticks, Runnable op) {
        return runTimedTicks(state, ticks, 1, op);
    }

    private static boolean runTimedTicks(CompoundTag state, int ticks, int increment, Runnable op) {
        int progress = state.getIntOr("progress", 0) + increment;
        if (progress >= ticks) {
            // upstream jam semantics: if any output cannot fit, the whole operation
            // rolls back — inputs are never consumed into a full-output machine.
            // Per-op guarding would miss multi-output crafts; snapshot/restore is exact.
            ListTag inBefore = state.getListOrEmpty("in").copy();
            ListTag outBefore = state.getListOrEmpty("out").copy();
            GIVE_FAILED.set(Boolean.FALSE);
            op.run();
            if (GIVE_FAILED.get()) {
                state.put("in", inBefore);
                state.put("out", outBefore);
                state.putInt("progress", ticks); // jammed at full progress, retried each tick
                GIVE_FAILED.set(Boolean.FALSE);
            } else {
                state.putInt("progress", 0);
            }
        } else {
            state.putInt("progress", progress);
        }
        return true; // counts as busy; pulls energy each tick like SF4
    }

    /** Quirp ids in spin order: up, down, left, right (upstream quirps array). */
    private static final String[] QUIRPS = {"QUIRP_UP", "QUIRP_DOWN", "QUIRP_LEFT", "QUIRP_RIGHT"};

    /** Oscillator generation: weighted random quirp into output. */
    private static void oscillate(CompoundTag state) {
        int[] chances = {25, 25, 25, 25};
        for (ItemStack in : inputs(state)) {
            String inId = SlimefunItems.idOf(in);
            if ("VERTICAL_POLARIZER".equals(inId)) {
                chances = new int[] {40, 40, 10, 10};
                break;
            }
            if ("HORIZONTAL_POLARIZER".equals(inId)) {
                chances = new int[] {10, 10, 40, 40};
                break;
            }
        }
        int roll = java.util.concurrent.ThreadLocalRandom.current().nextInt(100);
        int acc = 0;
        for (int i = 0; i < 4; i++) {
            acc += chances[i];
            if (roll < acc) {
                give(state, SlimefunItems.stack(QUIRPS[i]));
                return;
            }
        }
    }

    /** Zot charge lives in the visible lore line "Charge: x/1000" (upstream format). */
    private static final java.util.regex.Pattern ZOT_CHARGE =
            java.util.regex.Pattern.compile("Charge: (\\d+)/1000");
    private static final int ZOT_REQUIRED = 1000;

    static int zotCharge(ItemStack zot) {
        var lore = zot.get(DataComponents.LORE);
        if (lore == null) {
            return 0;
        }
        for (var line : lore.lines()) {
            var m = ZOT_CHARGE.matcher(line.getString());
            if (m.find()) {
                return Integer.parseInt(m.group(1));
            }
        }
        return 0;
    }

    static void setZotCharge(ItemStack zot, int charge) {
        var lore = zot.get(DataComponents.LORE);
        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
        if (lore != null) {
            lines.addAll(lore.lines());
        }
        var chargeLine = net.minecraft.network.chat.Component.literal("Charge: " + charge + "/" + ZOT_REQUIRED);
        boolean replaced = false;
        for (int i = 0; i < lines.size(); i++) {
            if (ZOT_CHARGE.matcher(lines.get(i).getString()).find()) {
                lines.set(i, chargeLine);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            lines.add(chargeLine);
        }
        zot.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(lines));
    }

    /** One overloader tick: feed one charge point into the first zot found in inputs. */
    private static boolean zotOverload(CompoundTag state) {
        ListTag inv = state.getListOrEmpty("in");
        int zotSlot = -1;
        ItemStack zot = ItemStack.EMPTY;
        String zotSpin = null;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            String sid = st.isEmpty() ? null : SlimefunItems.idOf(st);
            if (sid != null && st.getCount() == 1
                    && (sid.equals("ZOT_UP") || sid.equals("ZOT_DOWN") || sid.equals("ZOT_LEFT") || sid.equals("ZOT_RIGHT"))) {
                zotSlot = i;
                zot = st;
                zotSpin = sid.substring(4);
                break;
            }
        }
        if (zotSlot < 0) {
            return false;
        }
        int charge = zotCharge(zot);
        if (charge >= ZOT_REQUIRED) {
            return false;
        }
        // find first quirp input (not the zot slot)
        for (int i = 0; i < inv.size(); i++) {
            if (i == zotSlot) {
                continue;
            }
            ItemStack st = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            String sid = st.isEmpty() ? null : SlimefunItems.idOf(st);
            if (sid == null || !sid.startsWith("QUIRP_")) {
                continue;
            }
            String inpSpin = sid.substring(6);
            int cost = inpSpin.equals(zotSpin) ? 1 : 16;
            if (st.getCount() < cost) {
                return false;
            }
            st.shrink(cost);
            write(inv, i, st, state, "in");
            charge++;
            if (charge >= ZOT_REQUIRED) {
                // transform into tier-2 zot of the same spin
                ItemStack t2 = SlimefunItems.stack("ZOT_" + zotSpin + "_2");
                write(inv, zotSlot, t2, state, "in");
            } else {
                ItemStack updated = zot.copy();
                setZotCharge(updated, charge);
                write(inv, zotSlot, updated, state, "in");
            }
            return true;
        }
        return false;
    }

    private static List<ItemStack> inputs(CompoundTag state) {
        return state.getListOrEmpty("in").stream()
                .map(t -> Electric.decodeStack((CompoundTag) t))
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static boolean clayWaterPumpReady(ServerLevel level, String pos, CompoundTag state) {
        BlockPos p = Electric.blockPos(pos);
        BlockState self = level.getBlockState(p);
        if (!(self.getBlock() instanceof net.minecraft.world.level.block.DispenserBlock)) {
            return false;
        }
        BlockPos facing = p.relative(self.getValue(net.minecraft.world.level.block.DispenserBlock.FACING));
        if (!level.getBlockState(facing).is(net.minecraft.world.level.block.Blocks.WATER)
                || !level.getBlockState(facing).getFluidState().isSource()) {
            return false;
        }
        return hasInput(state, s -> s.is(Items.BUCKET));
    }

    private static void clayWaterPump(ServerLevel level, String pos, CompoundTag state) {
        BlockPos p = Electric.blockPos(pos);
        BlockState self = level.getBlockState(p);
        if (!(self.getBlock() instanceof net.minecraft.world.level.block.DispenserBlock)) {
            return;
        }
        BlockPos facing = p.relative(self.getValue(net.minecraft.world.level.block.DispenserBlock.FACING));
        if (!level.getBlockState(facing).is(net.minecraft.world.level.block.Blocks.WATER)
                || !level.getBlockState(facing).getFluidState().isSource()) {
            return;
        }
        if (take(state, s -> s.is(Items.BUCKET), 1).isEmpty()) {
            return;
        }
        give(state, new ItemStack(Items.WATER_BUCKET));
        level.setBlock(facing, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
    }

    private static boolean hasInput(CompoundTag state, java.util.function.Predicate<ItemStack> match) {
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (!s.isEmpty() && match.test(s)) {
                return true;
            }
        }
        return false;
    }

    private static ItemStack take(CompoundTag state, java.util.function.Predicate<ItemStack> match, int n) {
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (!s.isEmpty() && s.getCount() >= n && match.test(s)) {
                ItemStack taken = s.copyWithCount(n);
                s.shrink(n);
                write(inv, i, s, state, "in");
                return taken;
            }
        }
        return ItemStack.EMPTY;
    }

    static void give(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack cur = i < out.size() ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty()
                    || (ItemStack.isSameItemSameComponents(cur, stack) && cur.getCount() + stack.getCount() <= cur.getMaxStackSize())) {
                ItemStack merged = cur.isEmpty() ? stack : cur.copy();
                if (!cur.isEmpty()) {
                    merged.grow(stack.getCount());
                }
                write(out, i, merged, state, "out");
                return;
            }
        }
        GIVE_FAILED.set(Boolean.TRUE);
    }

    private static final ThreadLocal<Boolean> GIVE_FAILED = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** upstream AContainer jam semantics: when no output slot can hold the result
     *  the machine must NOT consume inputs — every op guards with this before
     *  taking, otherwise full-output machines voided the craft (same loss class
     *  as the ore-grinder fix, latent in the specials path). */
    private static boolean canFit(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack cur = i < out.size() ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty()
                    || (ItemStack.isSameItemSameComponents(cur, stack) && cur.getCount() + stack.getCount() <= cur.getMaxStackSize())) {
                return true;
            }
        }
        return false;
    }

    private static void write(ListTag inv, int i, ItemStack stack, CompoundTag state, String key) {
        while (inv.size() <= i) {
            inv.add(new CompoundTag());
        }
        inv.set(i, Electric.encodeStack(stack));
        state.put(key, inv);
    }

    // ---------------- machines ----------------

    public static boolean furnace(ServerLevel level, CompoundTag state) {
        return tickCoreTimed(com.slimefun.fabric.SlimefunStorage.get(level.getServer()), level, "",
                "ELECTRIC_FURNACE", "ElectricFurnace", 1, state, true);
    }

    private static void smelt(ServerLevel level, CompoundTag state) {
        var smelt = selectSmelt(level, state);
        if (smelt != null) {
            smelt.run();
        }
    }

    private static boolean addonFurnace(ServerLevel level, CompoundTag state, int speed) {
        var smelt = selectSmelt(level, state);
        if (smelt != null) {
            return runUpstreamTimed(state, 4, speed, smelt);
        }
        state.putInt("progress", 0);
        return false;
    }

    private static Runnable selectSmelt(ServerLevel level, CompoundTag state) {
        List<ItemStack> ins = inputs(state);
        var rm = level.getServer().getRecipeManager();
        for (ItemStack in : ins) {
            var found = rm.getRecipeFor(
                    net.minecraft.world.item.crafting.RecipeType.SMELTING,
                    new net.minecraft.world.item.crafting.SingleRecipeInput(in), level);
            if (found.isPresent()) {
                return () -> {
                    ItemStack result = found.get().value()
                            .assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(in));
                    take(state, s -> ItemStack.isSameItemSameComponents(s, in), 1);
                    give(state, result);
                };
            }
        }
        return null;
    }

    private static int pan(CompoundTag state) {
        var outputs = com.slimefun.fabric.crafting.SpecialMachines.panOutputs();
        for (ItemStack input : inputs(state)) {
            ItemStack[] table = outputs.get(input.getItem());
            if (table != null && table.length > 0) {
                ItemStack result = table[java.util.concurrent.ThreadLocalRandom.current().nextInt(table.length)];
                if (!result.isEmpty()) {
                    take(state, s -> s.is(input.getItem()), 1);
                    give(state, result.copy());
                    return input.is(Items.GRAVEL) ? 3 : 4;
                }
            }
        }
        return 0;
    }

    private static void addonPan(CompoundTag state) {
        for (var entry : com.slimefun.fabric.crafting.SpecialMachines.panOutputs().entrySet()) {
            if (!take(state, s -> s.is(entry.getKey()), 1).isEmpty()) {
                ItemStack[] table = entry.getValue();
                give(state, table[java.util.concurrent.ThreadLocalRandom.current().nextInt(table.length)].copy());
                return;
            }
        }
    }

    private static void dustWash(CompoundTag state, CompoundTag machine) {
        ItemStack sifted = take(state, s -> "SIFTED_ORE".equals(SlimefunItems.idOf(s)), 1);
        if (!sifted.isEmpty()) {
            if (machine != null && !hasFreeOutput(machine)) {
                return;
            }
            String dust = WASHER_DUSTS[java.util.concurrent.ThreadLocalRandom.current()
                    .nextInt(WASHER_DUSTS.length)];
            give(state, SlimefunItems.get(dust) != null ? SlimefunItems.stack(dust)
                    : new ItemStack(Items.FLINT));
            if (machine == null) {
                give(state, SlimefunItems.get("STONE_CHUNK") != null
                        ? SlimefunItems.stack("STONE_CHUNK") : ItemStack.EMPTY);
            }
            return;
        }
        ItemStack pulverized = take(state, s -> "PULVERIZED_ORE".equals(SlimefunItems.idOf(s)), 1);
        if (!pulverized.isEmpty() && SlimefunItems.get("PURE_ORE_CLUSTER") != null) {
            give(state, SlimefunItems.stack("PURE_ORE_CLUSTER"));
            return;
        }
        ItemStack sand = take(state, s -> s.is(Items.SAND), machine == null ? 2 : 1);
        if (!sand.isEmpty() && SlimefunItems.get("SALT") != null) {
            give(state, SlimefunItems.stack("SALT"));
        }
    }

    private static void drier(CompoundTag state) {
        List<ItemStack> ins = inputs(state);
        for (ItemStack s : ins) {
            String key = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().toUpperCase();
            ItemStack out = DRIER.get(key);
            if (out != null) {
                take(state, t -> ItemStack.isSameItemSameComponents(t, s), 1);
                give(state, out.copy());
                return;
            }
            if (s.is(net.minecraft.tags.ItemTags.SAPLINGS)) {
                take(state, t -> ItemStack.isSameItemSameComponents(t, s), 1);
                give(state, new ItemStack(Items.STICK, 2));
                return;
            }
            if (s.is(net.minecraft.tags.ItemTags.LEAVES)) {
                take(state, t -> ItemStack.isSameItemSameComponents(t, s), 1);
                give(state, new ItemStack(Items.STICK));
                return;
            }
        }
    }

    /** AutoBreeder: feed a nearby breedable adult one organic food -> love mode. */
    private static boolean autoBreed(ServerLevel level, String pos, CompoundTag state) {
        BlockPos bp = Electric.blockPos(pos);
        AABB box = new AABB(bp).inflate(4.0, 2.0, 4.0);
        ListTag inv = state.getListOrEmpty("in");
        for (net.minecraft.world.entity.animal.Animal animal :
                level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, box)) {
            if (!animal.canFallInLove() || animal.isBaby()) {
                continue;
            }
            for (int i = 0; i < inv.size(); i++) {
                ItemStack food = Electric.decodeStack(inv.getCompoundOrEmpty(i));
                if (food.isEmpty() || !isOrganicFood(food)) {
                    continue;
                }
                food.shrink(1);
                inv.set(i, food.isEmpty() ? new CompoundTag() : Electric.encodeStack(food));
                state.put("in", inv);
                animal.setInLove(null);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART,
                        animal.getX(), animal.getEyeY(), animal.getZ(), 8, 0.2, 0.2, 0.2, 0);
                return true;
            }
        }
        return false;
    }

    /** Cultivation fryer/grill (upstream PoweredKitchenMachineSimple): one input
     *  produce item converts to its FRIED/GRILLED byproduct per operation at a
     *  flat power cost (100/150). Conversion upstream is instant on button press;
     *  here it converts one item per slimefun tick — same throughput bound. */
    private static boolean kitchenPowered(CompoundTag state, String id) {
        String process = id.contains("FRYING") ? "FRIED" : "GRILLED";
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack input = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (input.isEmpty()) {
                continue;
            }
            String sfId = com.slimefun.fabric.SlimefunItems.idOf(input);
            String base;
            if (sfId != null && sfId.startsWith("CLT_")) {
                base = sfId.substring(4);
            } else if (sfId == null) {
                base = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(input.getItem())
                        .toString().replace("minecraft:", "").toUpperCase(java.util.Locale.ROOT);
            } else {
                continue;
            }
            String resultId = "CLT_" + process + "_" + base;
            if (com.slimefun.fabric.SlimefunItems.get(resultId) == null) {
                continue;
            }
            ItemStack result = com.slimefun.fabric.SlimefunItems.stack(resultId);
            if (result.isEmpty() || !canFit(state, result)) {
                continue;
            }
            input.shrink(1);
            write(inv, i, input, state, "in");
            give(state, result);
            return true;
        }
        return false;
    }

    /** Cultivation oven/finishing counter recipes (upstream CraftingKitchenMachine /
     *  PoweredKitchenMachineComplex). Inputs are multisets — upstream matches a 3x3
     *  positional grid, but the port's machine inventory is a flat input list without
     *  stable visual positions, so positional matching would be unplayable; multiset
     *  matching consumes exactly the upstream item counts per recipe (documented
     *  deviation: arrangement is not enforced). */
    private static final java.util.Map<String, java.util.List<java.util.Map.Entry<String, java.util.Map<String, Integer>>>> KITCHEN_RECIPES =
            new java.util.HashMap<>();

    private static void kitchen(String machine, String out, Object... itemCounts) {
        java.util.Map<String, Integer> inputs = new java.util.LinkedHashMap<>();
        for (int i = 0; i < itemCounts.length; i += 2) {
            inputs.merge((String) itemCounts[i], (Integer) itemCounts[i + 1], Integer::sum);
        }
        KITCHEN_RECIPES.computeIfAbsent(machine, k -> new java.util.ArrayList<>())
                .add(java.util.Map.entry(out, inputs));
    }

    static {
        kitchen("FINISHING", "CLT_LEMON_DROP", "CLT_BOILED_LEMON", 1, "CLT_BOILED_SUGAR", 1);
        kitchen("FINISHING", "CLT_PEANUT_BUTTER_JELLY_SANDWICH", "CLT_SLICED_BREAD", 2, "CLT_GRAPE_JELLY", 1, "CLT_PEANUT_BUTTER", 1, "CLT_STRAWBERRY_JELLY", 1);
        kitchen("FINISHING", "CLT_BACON_SANDWICH", "CLT_SLICED_BREAD", 2, "CLT_FRIED_PORKCHOP", 1);
        kitchen("FINISHING", "CLT_SALMON_NIGIRI", "CLT_SLICED_SALMON", 1, "CLT_BOILED_RICE", 1);
        kitchen("BAKING", "CLT_CAJUN_GARLIC_BUTTER_COD", "CLT_FRIED_COD", 1, "BUTTER", 1, "CLT_CHOPPED_GARLIC", 1, "CLT_GROUND_CAYENNE_PEPPER", 1);
        kitchen("BAKING", "CLT_SHAKSHUKA", "mc:EGG", 1, "CLT_CHOPPED_ONION", 1, "CLT_BELL_PEPPER", 1, "CLT_CHOPPED_GARLIC", 1, "CLT_GROUND_BELL_PEPPER", 1, "CLT_TOMATO", 1);
        kitchen("FINISHING", "CLT_FUGU", "CLT_SLICED_PUFFERFISH", 1, "CLT_BOILED_RICE", 1);
        kitchen("BAKING", "CLT_SHEPHERDS_PIE", "CHEESE", 2, "CLT_MASHED_POTATO", 1, "CLT_CHOPPED_CARROT", 1, "CLT_PEA", 1, "CLT_FRIED_ONION", 1, "CLT_GROUND_BEEF", 3);
        kitchen("FINISHING", "CLT_EGG_SALAD_SANDWICH", "CLT_SLICED_BREAD", 2, "CLT_CHOPPED_LETTUCE", 1, "CLT_EGG_SALAD", 1, "CLT_SLICED_TOMATO", 1);
        kitchen("BAKING", "CLT_CHICKEN_POT_PIE", "CLT_PIE_CRUST", 1, "CLT_CHOPPED_CARROT", 1, "CLT_CHOPPED_CHICKEN", 1, "CLT_CHOPPED_ONION", 1, "BUTTER", 1, "mc:MILK_BUCKET", 1, "CLT_GROUND_MUSTARD_SEEDS", 1);
        kitchen("BAKING", "CLT_CHICKEN_PASTA_BAKE", "CHEESE", 3, "CLT_PASTA", 3, "CLT_GROUND_GARLIC", 1, "mc:MILK_BUCKET", 1, "CLT_GROUND_MUSTARD_SEEDS", 1);
        kitchen("BAKING", "CLT_CHICKEN_ALFREDO_MAC_AND_CHEESE", "CHEESE", 2, "CLT_CHOPPED_BROCCOLI", 1, "CLT_PASTA", 2, "CLT_SLICED_CHICKEN", 1, "CLT_GROUND_GARLIC", 1, "HEAVY_CREAM", 1, "CLT_CHOPPED_ONION", 1);
        kitchen("BAKING", "CLT_SUGARED_SKULL", "CLT_GROUND_SUGAR", 3, "mc:SKELETON_SKULL", 1);
        kitchen("BAKING", "CLT_KEY_LIME_PIE", "CLT_BLENDED_LIME", 1, "HEAVY_CREAM", 1, "CLT_GROUND_LIME", 1, "mc:SUGAR", 1, "mc:EGG", 1, "BUTTER", 1, "CLT_BISCUIT_BASE", 3);
        kitchen("BAKING", "CLT_TAQUITO", "CHEESE", 1, "CLT_CHOPPED_CHICKEN", 1, "CLT_PICO_DE_GALLO", 1, "CLT_GROUND_CUMIN", 1, "CLT_CHOPPED_CHILLY_PEPPER", 1, "CLT_GROUND_PEPPER", 1, "CLT_TORTILLAS", 3);
        kitchen("FINISHING", "CLT_FRUIT_SALAD", "CLT_CHOPPED_APPLE", 1, "CLT_CHOPPED_PEAR", 1, "CLT_CHOPPED_ORANGE", 1, "CLT_CHOPPED_KIWI", 1, "CLT_CHOPPED_APRICOT", 1, "CLT_CHOPPED_BANANA", 1);
        kitchen("FINISHING", "CLT_CAESAR_SALAD", "CLT_CHOPPED_TOMATO", 1, "CLT_CHOPPED_LETTUCE", 1, "CLT_GRILLED_CHICKEN", 1, "CLT_GROUND_RAPESEED", 1, "CLT_SLICED_BELL_PEPPER", 1, "CLT_BLENDED_MUSTARD_SEEDS", 1);
        kitchen("FINISHING", "CLT_BOWL_OF_STEVE", "mc:PLAYER_HEAD", 1, "CLT_SLICED_TOMATO", 1, "CLT_SLICED_BELL_PEPPER", 1, "CLT_SLICED_CUCUMBER", 1, "CLT_CHOPPED_LETTUCE", 3);
        kitchen("BAKING", "CLT_BISCUIT", "CLT_BISCUIT_DOUGH", 1);
        kitchen("FINISHING", "CLT_COMPRESSED_BISCUIT", "CLT_BISCUIT", 9);
        kitchen("FINISHING", "CLT_GRILLED_SALMON_SALAD", "CLT_GRILLED_SALMON", 1, "CLT_SLICED_LETTUCE", 3, "CLT_SLICED_TOMATO", 1, "CLT_GROUND_RAPESEED", 1, "CLT_SLICED_RED_MUSHROOM", 1);
        kitchen("FINISHING", "CLT_WITHER_ROSE_SALAD", "mc:WITHER_ROSE", 1, "CLT_SLICED_LETTUCE", 3, "CLT_SLICED_TOMATO", 1, "CLT_GROUND_RAPESEED", 1, "CLT_SLICED_RED_MUSHROOM", 1);
        kitchen("FINISHING", "CLT_ORANGE_JUICE", "CLT_BLENDED_ORANGE", 1, "mc:GLASS", 1);
        kitchen("BAKING", "CLT_LASAGNA", "CLT_PASTA", 3, "CHEESE", 3, "CLT_CHOPPED_TOMATO", 2, "HEAVY_CREAM", 1);
        kitchen("FINISHING", "CLT_SPAGHETTI", "CLT_PASTA", 3);
        kitchen("BAKING", "CLT_SPAGHETTI_AND_MEATBALLS", "CLT_MEATBALLS", 1, "CLT_SPAGHETTI", 1);
        kitchen("FINISHING", "CLT_CHEESE_BURGER", "mc:BREAD", 2, "CHEESE", 1, "CLT_COOKED_BURGER_PATTY", 1, "CLT_SLICED_TOMATO", 1);
        kitchen("BAKING", "CLT_PIZZA_CHEESE", "CHEESE", 3, "CLT_BLENDED_TOMATO", 3, "CLT_DOUGH", 3);
        kitchen("BAKING", "CLT_PIZZA_MUSHROOM", "CHEESE", 2, "CLT_SLICED_RED_MUSHROOM", 1, "CLT_BLENDED_TOMATO", 3, "CLT_DOUGH", 3);
        kitchen("BAKING", "CLT_PIZZA_PEPPERONI", "CHEESE", 2, "CLT_SLICED_PEPPERONI", 1, "CLT_BLENDED_TOMATO", 3, "CLT_DOUGH", 3);
        kitchen("BAKING", "CLT_CHEESY_SCALLOPED_COURGETTE", "CHEESE", 2, "CLT_SLICED_COURGETTE", 3, "mc:MILK_BUCKET", 1, "CLT_CHOPPED_THYME", 1, "SALT", 1, "BUTTER", 1);
        kitchen("BAKING", "CLT_PECAN_PIE", "CLT_CHOPPED_PECAN", 3, "mc:EGG", 1, "mc:SUGAR", 1, "HEAVY_CREAM", 1, "CLT_PIE_CRUST", 3);
        kitchen("BAKING", "CLT_GARLIC_BUTTER_MUSHROOMS", "BUTTER", 3, "CLT_CHOPPED_THYME", 1, "CLT_CHOPPED_GARLIC", 1, "SALT", 1, "CLT_SLICED_BROWN_MUSHROOM", 3);
        kitchen("FINISHING", "CLT_BLUE_CANDY", "CLT_BOILED_SUGAR", 8, "mc:BLUE_DYE", 1);
        kitchen("FINISHING", "CLT_SOFT_BOILED_EGG", "CLT_BOILED_EGG", 1);
        kitchen("FINISHING", "CLT_RAMEN_BEEF", "CLT_BOILED_BEEF", 1, "CLT_PASTA", 1);
        kitchen("FINISHING", "CLT_RAMEN_CHICKEN", "CLT_BOILED_CHICKEN", 1, "CLT_PASTA", 1);
        kitchen("FINISHING", "CLT_RAMEN_SEAFOOD", "CLT_BOILED_COD", 1, "CLT_PASTA", 1);
        kitchen("FINISHING", "CLT_RAMEN_BEEF_HEARTY", "CLT_SPINACH", 1, "CLT_PEA", 1, "CLT_FRIED_EGG", 1, "mc:CARROT", 1, "CLT_RAMEN_BEEF", 1, "CLT_FRIED_BELL_PEPPER", 1, "CLT_CHOPPED_GINGER", 1, "CLT_CHOPPED_PARSLEY", 1, "CLT_CHOPPED_GARLIC", 1);
        kitchen("FINISHING", "CLT_RAMEN_CHICKEN_HEARTY", "CLT_CHOPPED_ONION", 1, "BUTTER", 1, "CLT_CHOPPED_RED_MUSHROOM", 1, "SALT", 1, "CLT_RAMEN_CHICKEN", 1, "CLT_SLICED_CHILLY_PEPPER", 1, "CLT_CHOPPED_GINGER", 1, "CLT_CHOPPED_PARSLEY", 1, "CLT_CHOPPED_GARLIC", 1);
        kitchen("FINISHING", "CLT_RAMEN_SEAFOOD_HEARTY", "CLT_BOILED_EGG", 1, "CLT_GRILLED_PUFFERFISH", 1, "CLT_CURRY_LEAF", 1, "CLT_SLICED_LIME", 1, "CLT_RAMEN_SEAFOOD", 1, "CLT_GRILLED_SALMON", 1, "CLT_CHOPPED_GINGER", 1, "CLT_CHOPPED_CILANTRO", 1, "CLT_CHOPPED_GARLIC", 1);
        kitchen("BAKING", "CLT_BAGEL", "SALT", 1, "CLT_DOUGH", 1);
        kitchen("FINISHING", "CLT_BAGEL_BITE", "CHEESE", 1, "CLT_BLENDED_TOMATO", 1, "CLT_BAGEL", 1);
        kitchen("FINISHING", "CLT_BAGEL_CREAM_CHEESE", "CLT_BAGEL", 1, "CLT_CREAM_CHEESE", 1);
        kitchen("BAKING", "CLT_MEATLOAF", "CLT_KETCHUP", 1, "mc:EGG", 1, "CLT_CHOPPED_BREAD", 1, "mc:MILK_BUCKET", 1, "CLT_GROUND_BEEF", 1, "CLT_CHOPPED_THYME", 1, "SALT", 1, "CLT_CHOPPED_ONION", 1, "CLT_MUSTARD", 1);
        kitchen("FINISHING", "CLT_SOYLENT", "CLT_BLENDED_BEEF", 1, "CLT_BLENDED_BANANA", 1, "CLT_BLENDED_COCOA_BEANS", 1, "CLT_BLENDED_AVOCADO", 1, "mc:WATER_BUCKET", 1, "CLT_BLENDED_VANILLA", 1, "CLT_BLENDED_SPINACH", 1, "CLT_BLENDED_SOY_BEANS", 1, "mc:ICE", 1);
        kitchen("FINISHING", "CLT_TATER_TOTS", "SALT", 1, "CLT_FRIED_POTATO", 1);
        kitchen("FINISHING", "CLT_SWEET_BEEHIVE", "mc:HONEYCOMB", 3, "mc:BEEHIVE", 1);
        kitchen("BAKING", "CLT_CINNAMON_ROLL", "CLT_DOUGH", 7, "mc:SUGAR", 1, "CLT_GROUND_CINNAMON", 1);
    }

    /** Oven/finishing conversion: one craft per slimefun tick when inputs cover a
     *  recipe exactly (times count) and output fits. */
    private static boolean kitchenCraft(CompoundTag state, String id) {
        String machine = id.contains("OVEN") ? "BAKING" : "FINISHING";
        var recipes = KITCHEN_RECIPES.get(machine);
        if (recipes == null) {
            return false;
        }
        // multiset of current inputs
        ListTag inv = state.getListOrEmpty("in");
        java.util.Map<String, Integer> available = new java.util.HashMap<>();
        java.util.List<ItemStack> decoded = new java.util.ArrayList<>();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            decoded.add(s);
            if (!s.isEmpty()) {
                String key = kitchenKey(s);
                if (key != null) {
                    available.merge(key, s.getCount(), Integer::sum);
                }
            }
        }
        for (var recipe : recipes) {
            java.util.Map<String, Integer> need = recipe.getValue();
            boolean ok = true;
            for (var e : need.entrySet()) {
                if (available.getOrDefault(e.getKey(), 0) < e.getValue()) {
                    ok = false;
                    break;
                }
            }
            if (!ok) {
                continue;
            }
            ItemStack result = com.slimefun.fabric.SlimefunItems.stack(recipe.getKey());
            if (result.isEmpty() || !canFit(state, result)) {
                return false;
            }
            // consume exact counts across slots
            java.util.Map<String, Integer> remaining = new java.util.HashMap<>(need);
            for (int i = 0; i < decoded.size(); i++) {
                ItemStack s = decoded.get(i);
                if (s.isEmpty()) {
                    continue;
                }
                String key = kitchenKey(s);
                Integer left = remaining.get(key);
                if (left == null || left <= 0) {
                    continue;
                }
                int use = Math.min(left, s.getCount());
                s.shrink(use);
                remaining.put(key, left - use);
                write(inv, i, s, state, "in");
            }
            give(state, result);
            return true;
        }
        return false;
    }

    private static String kitchenKey(ItemStack s) {
        String sfId = com.slimefun.fabric.SlimefunItems.idOf(s);
        if (sfId != null) {
            return sfId;
        }
        return "mc:" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem())
                .toString().replace("minecraft:", "").toUpperCase(java.util.Locale.ROOT);
    }

    /** AutoAnvil: damaged item + DUCT_TAPE -> item repaired by repairPercent% of max durability. */
    private static void autoAnvil(CompoundTag state, int repairPercent) {
        ListTag inv = state.getListOrEmpty("in");
        int itemSlot = -1, tapeSlot = -1;
        for (int i = 0; i < inv.size() && i < 2; i++) {
            ItemStack st = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (st.isEmpty()) {
                continue;
            }
            if ("DUCT_TAPE".equals(com.slimefun.fabric.SlimefunItems.idOf(st))) {
                tapeSlot = i;
            } else if (st.getMaxDamage() > 0 && st.getDamageValue() > 0) {
                itemSlot = i;
            }
        }
        if (itemSlot < 0 || tapeSlot < 0) {
            return;
        }
        ItemStack repaired = Electric.decodeStack(inv.getCompoundOrEmpty(itemSlot));
        repaired.setDamageValue(Math.max(0,
                repaired.getDamageValue() - repaired.getMaxDamage() * repairPercent / 100));
        shrinkSlot(inv, itemSlot);
        shrinkSlot(inv, tapeSlot);
        state.put("in", inv);
        give(state, repaired);
    }

    private static void shrinkSlot(ListTag inv, int i) {
        ItemStack st = Electric.decodeStack(inv.getCompoundOrEmpty(i));
        st.shrink(1);
        inv.set(i, st.isEmpty() ? new CompoundTag() : Electric.encodeStack(st));
    }

    /**
     * AutoEnchanter/AutoDisenchanter (SF4 AbstractEnchantmentMachine):
     * enchanter consumes an enchanted book + item, applies up to 10 applicable
     * enchants (level ≤ 10, no downgrades) and returns the stripped book;
     * disenchanter consumes an item + plain book and moves all enchants onto
     * the book. Recipe time is 75/90 ticks per enchantment divided by speed.
     */
    private static int prepareEnchant(CompoundTag state, boolean onto, int speed) {
        int count = applicableEnchants(state, onto);
        if (count <= 0) {
            return 0;
        }
        enchantMerge(state, onto);
        return 2 * ((onto ? 75 : 90) * count / speed);
    }

    private static boolean addonEnchant(CompoundTag state, boolean onto, int speed) {
        int count = applicableEnchants(state, onto);
        if (count <= 0) {
            state.putInt("progress", 0);
            return false;
        }
        int target = Math.max(1, 2 * ((onto ? 75 : 90) * count / speed) / speed);
        int progress = state.getIntOr("progress", 0) + 1;
        if (progress >= target) {
            state.putInt("progress", 0);
            enchantMerge(state, onto);
        } else {
            state.putInt("progress", progress);
        }
        return true;
    }

    /** Counts the enchantments that would move this operation (SF4's validation). */
    private static int applicableEnchants(CompoundTag state, boolean onto) {
        ListTag inv = state.getListOrEmpty("in");
        ItemStack a = inv.size() > 0 ? Electric.decodeStack(inv.getCompoundOrEmpty(0)) : ItemStack.EMPTY;
        ItemStack b = inv.size() > 1 ? Electric.decodeStack(inv.getCompoundOrEmpty(1)) : ItemStack.EMPTY;
        if (onto) {
            ItemStack book = a.is(Items.ENCHANTED_BOOK) ? a : b;
            ItemStack target = a.is(Items.ENCHANTED_BOOK) ? b : a;
            if (target.isEmpty() || !book.is(Items.ENCHANTED_BOOK)) {
                return 0;
            }
            ItemEnchantments stored = book.get(DataComponents.STORED_ENCHANTMENTS);
            if (stored == null || stored.isEmpty() || stored.size() > 10) {
                return 0;
            }
            int count = 0;
            for (var h : stored.keySet()) {
                if (stored.getLevel(h) > 10 || !h.value().canEnchant(target)) {
                    continue;
                }
                int current = target.getOrDefault(DataComponents.ENCHANTMENTS,
                        ItemEnchantments.EMPTY).getLevel(h);
                if (current < stored.getLevel(h)) {
                    count++;
                }
            }
            return count;
        }
        ItemStack book = a.is(Items.BOOK) ? a : b;
        ItemStack item = a.is(Items.BOOK) ? b : a;
        if (item.isEmpty() || !book.is(Items.BOOK) || !disenchantable(item)) {
            return 0;
        }
        ItemEnchantments ench = item.get(DataComponents.ENCHANTMENTS);
        if (ench == null || ench.isEmpty() || ench.size() > 10) {
            return 0;
        }
        for (var h : ench.keySet()) {
            if (ench.getLevel(h) > 10) {
                return 0;
            }
        }
        return ench.size();
    }

    /** SF4 isDisenchantable: not a book, slimefun items must allow disenchanting. */
    private static boolean disenchantable(ItemStack item) {
        return !item.is(Items.BOOK)
                && !item.is(Items.ENCHANTED_BOOK)
                && !"STAFF_ELEMENTAL_FIRE".equals(
                        com.slimefun.fabric.SlimefunItems.idOf(item));
    }

    private static void enchantMerge(CompoundTag state, boolean onto) {
        ListTag inv = state.getListOrEmpty("in");
        ItemStack a = inv.size() > 0 ? Electric.decodeStack(inv.getCompoundOrEmpty(0)) : ItemStack.EMPTY;
        ItemStack b = inv.size() > 1 ? Electric.decodeStack(inv.getCompoundOrEmpty(1)) : ItemStack.EMPTY;
        if (onto) {
            int bookIdx = a.is(Items.ENCHANTED_BOOK) ? 0 : 1;
            ItemStack book = bookIdx == 0 ? a : b;
            ItemStack target = bookIdx == 0 ? b : a;
            ItemEnchantments stored = book.get(DataComponents.STORED_ENCHANTMENTS);
            var mutable = new ItemEnchantments.Mutable(
                    target.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
            for (var h : stored.keySet()) {
                if (stored.getLevel(h) <= 10 && h.value().canEnchant(target)
                        && mutable.getLevel(h) < stored.getLevel(h)) {
                    mutable.set(h, stored.getLevel(h));
                }
            }
            ItemStack result = target.copy();
            result.setCount(1);
            result.set(DataComponents.ENCHANTMENTS, mutable.toImmutable());
            consumeOne(inv, bookIdx == 0 ? 1 : 0);
            consumeOne(inv, bookIdx);
            state.put("in", inv);
            give(state, result);
            give(state, new ItemStack(Items.BOOK));
        } else {
            int itemIdx = a.is(Items.BOOK) ? 1 : 0;
            ItemStack item = itemIdx == 0 ? a : b;
            ItemEnchantments ench = item.get(DataComponents.ENCHANTMENTS);
            ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
            book.set(DataComponents.STORED_ENCHANTMENTS, ench);
            ItemStack stripped = item.copy();
            stripped.setCount(1);
            stripped.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
            consumeOne(inv, itemIdx);
            consumeOne(inv, itemIdx == 0 ? 1 : 0);
            state.put("in", inv);
            give(state, stripped);
            give(state, book);
        }
    }

    private static void consumeOne(ListTag inv, int slot) {
        ItemStack s = Electric.decodeStack(inv.getCompoundOrEmpty(slot));
        s.shrink(1);
        inv.set(slot, s.isEmpty() ? new CompoundTag() : Electric.encodeStack(s));
    }

    /**
     * BookBinder: merges two enchanted books. Same-enchant levels combine
     * anvil-style (+1, capped at the vanilla max), differing levels keep the
     * higher (capped); conflicting enchantments are skipped; books containing
     * above-max enchantments are rejected; the result must differ from both
     * inputs. Time is 25 * (mergedCount / speed) machine ticks.
     */
    private static int prepareBookBind(CompoundTag state, int speed) {
        ListTag inv = state.getListOrEmpty("in");
        ItemStack a = inv.size() > 0 ? Electric.decodeStack(inv.getCompoundOrEmpty(0)) : ItemStack.EMPTY;
        ItemStack b = inv.size() > 1 ? Electric.decodeStack(inv.getCompoundOrEmpty(1)) : ItemStack.EMPTY;
        ItemEnchantments ea = a.is(Items.ENCHANTED_BOOK)
                ? a.get(DataComponents.STORED_ENCHANTMENTS) : null;
        ItemEnchantments eb = b.is(Items.ENCHANTED_BOOK)
                ? b.get(DataComponents.STORED_ENCHANTMENTS) : null;
        if (ea == null || ea.isEmpty() || eb == null || eb.isEmpty()) {
            return 0;
        }
        // reject books holding above-vanilla-max enchantments
        for (ItemEnchantments e : List.of(ea, eb)) {
            for (var h : e.keySet()) {
                if (e.getLevel(h) > h.value().getMaxLevel()) {
                    return 0;
                }
            }
        }
        var merged = new java.util.LinkedHashMap<
                net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>,
                Integer>();
        ea.entrySet().forEach(en -> merged.put(en.getKey(), en.getValue()));
        for (var en : eb.entrySet()) {
            var key = en.getKey();
            boolean conflicts = merged.keySet().stream().anyMatch(
                    h -> !h.equals(key) && !net.minecraft.world.item.enchantment.Enchantment
                            .areCompatible(h, key));
            if (conflicts) {
                continue;
            }
            merged.merge(key, en.getValue(), (l1, l2) -> {
                int max = key.value().getMaxLevel();
                return Math.min(l1.equals(l2) ? l1 + 1 : Math.max(l1, l2), max);
            });
        }
        if (merged.isEmpty()
                || merged.equals(toMap(ea)) || merged.equals(toMap(eb))) {
            return 0;
        }
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        var mutable = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        merged.forEach(mutable::set);
        book.set(DataComponents.STORED_ENCHANTMENTS, mutable.toImmutable());
        consumeOne(inv, 0);
        consumeOne(inv, 1);
        state.put("in", inv);
        give(state, book);
        return 50 * (merged.size() / speed);
    }

    private static java.util.Map<net.minecraft.core.Holder<
            net.minecraft.world.item.enchantment.Enchantment>, Integer> toMap(ItemEnchantments e) {
        var map = new java.util.LinkedHashMap<net.minecraft.core.Holder<
                net.minecraft.world.item.enchantment.Enchantment>, Integer>();
        e.entrySet().forEach(en -> map.put(en.getKey(), en.getValue()));
        return map;
    }

    private static ItemStack geoStack(GeoResources.Resource resource) {
        return SlimefunItems.get(resource.itemId()) != null
                ? SlimefunItems.stack(resource.itemId())
                : new ItemStack(BuiltInRegistries.ITEM.getValue(
                        net.minecraft.resources.Identifier.parse(resource.itemId())));
    }

    private static void addonGeoMine(ServerLevel level, String pos, CompoundTag state) {
        BlockPos at = Electric.blockPos(pos);
        var resource = GeoResources.nextMinable(level, at);
        if (resource != null && GeoResources.consume(level, at, resource.key(), 1)) {
            give(state, geoStack(resource));
        }
    }

    /** GEO miner: pulls from the chunk's resource supplies (first minable, registry order). */
    /** Charging bench: adds its energy-per-tick to every rechargeable item inside. */
    private static boolean chargeItems(CompoundTag state, Electric.MachineCfg cfg) {
        ListTag inv = state.getListOrEmpty("in");
        boolean working = false;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            // SF4 #4184: the bench only recharges ItemStacks of exactly 1 item.
            if (s.getCount() != 1) {
                continue;
            }
            if (com.slimefun.fabric.item.Gadgets.addCharge(s, cfg.energy())) {
                write(inv, i, s, state, "in");
                working = true;
            }
        }
        return working;
    }

    /** crop_growth_accelerator_blocks: #crops + beetroots, carrots, potatoes,
     * wheat, melon_stem, pumpkin_stem, nether_wart, cocoa, sweet_berry_bush. */
    private static boolean isAcceleratorCrop(BlockState state) {
        if (state.getBlock() instanceof CropBlock
                || state.is(net.minecraft.world.level.block.Blocks.BEETROOTS)
                || state.is(net.minecraft.world.level.block.Blocks.MELON_STEM)
                || state.is(net.minecraft.world.level.block.Blocks.PUMPKIN_STEM)
                || state.is(net.minecraft.world.level.block.Blocks.NETHER_WART)
                || state.is(net.minecraft.world.level.block.Blocks.COCOA)
                || state.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)) {
            return state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_1)
                    || state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2)
                    || state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3)
                    || state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7)
                    || state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_15)
                    || state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_25);
        }
        return false;
    }

    private static boolean grow(ServerLevel level, String pos, String id, CompoundTag mstate) {
        // upstream CropGrowthAccelerator.grow: one growth pulse costs one organic
        // FERTILIZER from the inputs (no fertilizer, no work — the machine is not free)
        // upstream matches any organic-fertilizer variant (non-DistinctiveItem visual match)
        if (take(mstate, MachineSpecials::isFertilizer, 1).isEmpty()) {
            return false;
        }
        // upstream radii: tier1 3, tier2 4; only crops at the machine's own Y level
        int radius = id.endsWith("_2") ? 4 : 3;
        BlockPos center = Electric.blockPos(pos);
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-radius, 0, -radius), center.offset(radius, 0, radius))) {
            var state = level.getBlockState(p);
            if (!isAcceleratorCrop(state)) {
                continue;
            }
            var ageProp = net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_1;
            for (var prop : new net.minecraft.world.level.block.state.properties.IntegerProperty[] {
                    net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_1,
                    net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2,
                    net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3,
                    net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7,
                    net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_15,
                    net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_25}) {
                if (state.hasProperty(prop)) {
                    ageProp = prop;
                    break;
                }
            }
            int age = state.getValue(ageProp);
            int max = ageProp.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
            if (age < max) {
                level.setBlock(p, state.setValue(ageProp, age + 1), 3);
                level.levelEvent(2005, p, 0);
                return true;
            }
        }
        return false;
    }

    /**
     * ProduceCollector gate: an input item (BUCKET/BOWL) is present and a
     * matching adult animal (cow/goat resp. mooshroom) is within range 2.
     */
    // upstream supreme MobCollector: input tool + required nearby entity -> produce.
    // bottle=fill, shears=harvest (tool not consumed upstream), sword/ingot=kill-drops
    private static final String[][] MOB_COLLECT = {
            {"GLASS_BOTTLE", "HONEY_BOTTLE", "bee"}, {"GLASS_BOTTLE", "INK_SAC", "squid"},
            {"GLASS_BOTTLE", "GLOW_INK_SAC", "glow_squid"}, {"GLASS_BOTTLE", "DRAGON_BREATH", "ender_dragon"},
            {"SHEARS", "HONEYCOMB", "bee"}, {"SHEARS", "LEATHER", "cow"},
            {"SHEARS", "FEATHER", "chicken"}, {"SHEARS", "SPONGE", "guardian"},
            {"SHEARS", "SPIDER_EYE", "spider"}, {"SHEARS", "COAL", "wither_skeleton"},
            {"IRON_SWORD", "PHANTOM_MEMBRANE", "phantom"}, {"IRON_SWORD", "ROTTEN_FLESH", "zombie"},
            {"IRON_SWORD", "BONE", "skeleton"}, {"IRON_SWORD", "GUNPOWDER", "creeper"},
            {"IRON_SWORD", "SLIME_BALL", "slime"}, {"IRON_SWORD", "STRING", "spider"},
            {"IRON_SWORD", "WITHER_SKELETON_SKULL", "wither_skeleton"}, {"IRON_SWORD", "ENDER_PEARL", "enderman"},
            {"IRON_SWORD", "BLAZE_ROD", "blaze"}, {"IRON_SWORD", "MAGMA_CREAM", "magma_cube"},
            {"IRON_SWORD", "NETHER_STAR", "wither"}, {"IRON_SWORD", "GHAST_TEAR", "ghast"},
            {"IRON_SWORD", "TOTEM_OF_UNDYING", "ravager"}, {"IRON_SWORD", "BEEF", "cow"},
            {"IRON_SWORD", "PORKCHOP", "pig"}, {"IRON_SWORD", "CHICKEN", "chicken"},
            {"IRON_SWORD", "MUTTON", "sheep"}, {"IRON_SWORD", "SNOWBALL", "snowman"},
            {"IRON_SWORD", "IRON_INGOT", "iron_golem"}, {"IRON_SWORD", "NAUTILUS_SHELL", "drowned"},
            {"IRON_SWORD", "PRISMARINE_SHARD", "guardian"}, {"IRON_SWORD", "PRISMARINE_CRYSTALS", "elder_guardian"},
            {"IRON_SWORD", "GLASS_BOTTLE", "witch"}, {"GOLD_INGOT", "IRON_SWORD", "piglin"},
    };
    private static final String[][] MOB_COLLECT_SF = {
            {"GLASS_BOTTLE", "FILLED_FLASK_OF_KNOWLEDGE", "wither"},
            {"SHEARS", "COMPRESSED_CARBON", "wither"},
            {"SHEARS", "BASIC_CIRCUIT_BOARD", "iron_golem"},
    };

    private static boolean supremeMachine(String pos) {
        return pos.contains("SUPREME") || true; // id-scoped below via machine id lookup
    }

    private static int collectRange(String pos) {
        return 4; // tier-dependent upstream (4/8/16); flattened — documented deviation
    }

    private static boolean entityNearby(ServerLevel level, BlockPos p, String entityPath, int range) {
        AABB box = new AABB(p).inflate(range);
        var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getValue(net.minecraft.resources.Identifier.withDefaultNamespace(entityPath));
        if (type == null) {
            return false;
        }
        final net.minecraft.world.entity.EntityType<?> ft = type;
        return !level.getEntities((net.minecraft.world.entity.Entity) null, box,
                e -> e.getType() == ft).isEmpty();
    }

    private static boolean sheepOfColorNearby(ServerLevel level, BlockPos p, int range,
            net.minecraft.world.item.DyeColor color) {
        AABB box = new AABB(p).inflate(range);
        return !level.getEntities((net.minecraft.world.entity.Entity) null, box,
                e -> e instanceof net.minecraft.world.entity.animal.sheep.Sheep sh
                        && sh.getColor() == color && !sh.isSheared()).isEmpty();
    }

    private static final String[] WOOL_COLORS = {"WHITE", "ORANGE", "MAGENTA", "LIGHT_BLUE", "YELLOW",
            "LIME", "PINK", "GRAY", "LIGHT_GRAY", "CYAN", "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK"};

    private static boolean produceReady(ServerLevel level, String pos, CompoundTag state) {
        BlockPos p = Electric.blockPos(pos);
        AABB box = new AABB(p).inflate(2);
        String machId = com.slimefun.fabric.SlimefunBlocks.idAt(level, p);
        boolean supreme = machId != null && machId.startsWith("SUPREME_MOB_COLLECTOR");
        for (ItemStack in : inputs(state)) {
            if (in.is(Items.BUCKET) && hasAnimal(level, box,
                    e -> (e instanceof net.minecraft.world.entity.animal.cow.Cow
                            || e instanceof net.minecraft.world.entity.animal.goat.Goat)
                            && !((net.minecraft.world.entity.AgeableMob) e).isBaby())) {
                return true;
            }
            if (in.is(Items.BOWL) && hasAnimal(level, box,
                    e -> e instanceof net.minecraft.world.entity.animal.cow.MushroomCow
                            && !((net.minecraft.world.entity.AgeableMob) e).isBaby())) {
                return true;
            }
            if (supreme) {
                int range = collectRange(pos);
                String inName = net.minecraft.core.registries.BuiltInRegistries.ITEM
                        .getKey(in.getItem()).getPath().toUpperCase(java.util.Locale.ROOT);
                for (String[] row : MOB_COLLECT) {
                    if (row[0].equals(inName) && entityNearby(level, p, row[2], range)) {
                        return true;
                    }
                }
                for (String[] row : MOB_COLLECT_SF) {
                    if (row[0].equals(inName) && entityNearby(level, p, row[2], range)) {
                        return true;
                    }
                }
                if (in.is(Items.SHEARS)) {
                    for (String c : WOOL_COLORS) {
                        if (sheepOfColorNearby(level, p, range, net.minecraft.world.item.DyeColor.valueOf(c))) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private static boolean hasAnimal(ServerLevel level, AABB box,
            java.util.function.Predicate<net.minecraft.world.entity.Entity> pred) {
        return !level.getEntities((net.minecraft.world.entity.Entity) null, box, pred).isEmpty();
    }

    /** ProduceCollector: consume the input and produce milk/stew. */
    private static void produceCollect(ServerLevel level, String pos, CompoundTag state) {
        BlockPos p = Electric.blockPos(pos);
        AABB box = new AABB(p).inflate(2);
        String machId = com.slimefun.fabric.SlimefunBlocks.idAt(level, p);
        boolean supreme = machId != null && machId.startsWith("SUPREME_MOB_COLLECTOR");
        if (supreme) {
            int range = collectRange(pos);
            int speed = Math.max(1, com.slimefun.fabric.electric.Electric.machine(machId) != null
                    ? com.slimefun.fabric.electric.Electric.machine(machId).speed() : 1);
            // upstream: input/output counts scale with machine speed; shears are tools
            // and not consumed (deviation: sword/ingot consumed per upstream kill abstraction)
            for (String[] row : MOB_COLLECT) {
                if (!entityNearby(level, p, row[2], range)) {
                    continue;
                }
                net.minecraft.world.item.Item inItem = net.minecraft.core.registries.BuiltInRegistries.ITEM
                        .getValue(net.minecraft.resources.Identifier.withDefaultNamespace(row[0].toLowerCase(java.util.Locale.ROOT)));
                net.minecraft.world.item.Item outItem = net.minecraft.core.registries.BuiltInRegistries.ITEM
                        .getValue(net.minecraft.resources.Identifier.withDefaultNamespace(row[1].toLowerCase(java.util.Locale.ROOT)));
                if (inItem == null || outItem == null) {
                    continue;
                }
                boolean tool = row[0].equals("SHEARS");
                if (tool ? !inputs(state).stream().anyMatch(st -> st.getItem() == inItem)
                        : take(state, st -> st.getItem() == inItem, speed).isEmpty()) {
                    continue;
                }
                give(state, new ItemStack(outItem, speed));
                return;
            }
            for (String[] row : MOB_COLLECT_SF) {
                if (!entityNearby(level, p, row[2], range)) {
                    continue;
                }
                net.minecraft.world.item.Item inItem = net.minecraft.core.registries.BuiltInRegistries.ITEM
                        .getValue(net.minecraft.resources.Identifier.withDefaultNamespace(row[0].toLowerCase(java.util.Locale.ROOT)));
                boolean tool = row[0].equals("SHEARS");
                if (tool ? !inputs(state).stream().anyMatch(st -> st.getItem() == inItem)
                        : take(state, st -> st.getItem() == inItem, speed).isEmpty()) {
                    continue;
                }
                give(state, SlimefunItems.stack(row[1], speed));
                return;
            }
            if (!inputs(state).stream().noneMatch(st -> st.is(Items.SHEARS))) {
                for (String c : WOOL_COLORS) {
                    if (sheepOfColorNearby(level, p, range, net.minecraft.world.item.DyeColor.valueOf(c))) {
                        net.minecraft.world.item.Item wool = net.minecraft.core.registries.BuiltInRegistries.ITEM
                                .getValue(net.minecraft.resources.Identifier
                                        .withDefaultNamespace(c.toLowerCase(java.util.Locale.ROOT) + "_wool"));
                        if (wool != null) {
                            give(state, new ItemStack(wool, speed));
                            return;
                        }
                    }
                }
            }
            return;
        }
        collectCoreProduce(level, p, state);
    }

    private static void collectCoreProduce(ServerLevel level, BlockPos p, CompoundTag state) {
        AABB box = new AABB(p).inflate(2);
        if (hasAnimal(level, box, e -> (e instanceof net.minecraft.world.entity.animal.cow.Cow
                || e instanceof net.minecraft.world.entity.animal.goat.Goat)
                && !((net.minecraft.world.entity.AgeableMob) e).isBaby())
                && !take(state, s -> s.is(Items.BUCKET), 1).isEmpty()) {
            give(state, new ItemStack(Items.MILK_BUCKET));
            return;
        }
        if (hasAnimal(level, box, e -> e instanceof net.minecraft.world.entity.animal.cow.MushroomCow
                && !((net.minecraft.world.entity.AgeableMob) e).isBaby())
                && !take(state, s -> s.is(Items.BOWL), 1).isEmpty()) {
            give(state, new ItemStack(Items.MUSHROOM_STEW));
        }
    }

    /**
     * AbstractEntityAssembler: every 60 ticks, if enabled, consumes head+body
     * items and spawns the entity offset blocks above. The machine's two
     * input slots hold head items in the first and body items in the second.
     */
    private static boolean entityAssembler(ServerLevel level, String pos, CompoundTag state,
            ItemStack head, ItemStack body, java.util.function.Supplier<net.minecraft.world.entity.EntityType<?>> type) {
        int lifetime = state.getIntOr("asm_lifetime", 0) + 1;
        state.putInt("asm_lifetime", lifetime);
        if (lifetime % 60 != 0 || !state.getBooleanOr("enabled", false)) {
            return false;
        }
        ListTag inv = state.getListOrEmpty("in");
        ItemStack headSlot = inv.size() > 0 ? Electric.decodeStack(inv.getCompoundOrEmpty(0)) : ItemStack.EMPTY;
        ItemStack bodySlot = inv.size() > 1 ? Electric.decodeStack(inv.getCompoundOrEmpty(1)) : ItemStack.EMPTY;
        if (headSlot.getCount() < head.getCount() || !ItemStack.isSameItem(headSlot, head)
                || bodySlot.getCount() < body.getCount() || !ItemStack.isSameItem(bodySlot, body)) {
            return false;
        }
        headSlot.shrink(head.getCount());
        bodySlot.shrink(body.getCount());
        write(inv, 0, headSlot, state, "in");
        write(inv, 1, bodySlot, state, "in");
        BlockPos p = Electric.blockPos(pos);
        double offset = state.getDoubleOr("offset", 3.0);
        var et = type.get();
        if (et != null) {
            var entity = et.spawn(level, p, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
            if (entity != null) {
                entity.setPos(p.getX() + 0.5, p.getY() + offset, p.getZ() + 0.5);
            }
        }
        level.levelEvent(2001, p, net.minecraft.world.level.block.Block.getId(
                body.getItem() instanceof net.minecraft.world.item.BlockItem bi
                        ? bi.getBlock().defaultBlockState()
                        : Blocks.IRON_BLOCK.defaultBlockState()));
        return true;
    }

    private static boolean mobTechCollect(ServerLevel level, String posKey, String id, CompoundTag state) {
        int range = id.endsWith("_III") ? 9 : id.endsWith("_II") ? 6 : 3;
        String[] p = posKey.split(";");
        if (p.length != 4) return false;
        BlockPos pos = new BlockPos(Integer.parseInt(p[p.length - 3]), Integer.parseInt(p[p.length - 2]),
                Integer.parseInt(p[p.length - 1]));
        int progress = state.getIntOr("progress", 0);
        String producing = state.getStringOr("mt_producing", "");
        if (progress > 0) {
            if (progress + 1 >= 30) { // 15s at 2 machine ticks/s
                var mob = findCollectorMob(level, pos, range, producing);
                if (mob != null) {
                    mob.discard();
                    give(state, com.slimefun.fabric.SlimefunItems.stack(producing));
                }
                state.putInt("progress", 0);
                state.putString("mt_producing", "");
            } else {
                state.putInt("progress", progress + 1);
            }
            return true;
        }
        // start: scan for a mob in range first (upstream order: mob match drives the
        // recipe), then consume one EMPTY_MOBTECH from the input inventory
        for (String card : new String[]{"SUPREME_SIMPLE_BEE", "SUPREME_SIMPLE_GOLEM", "SUPREME_SIMPLE_ZOMBIE"}) {
            if (findCollectorMob(level, pos, range, card) != null && takeOneOf(state, "SUPREME_EMPTY_MOBTECH")) {
                state.putString("mt_producing", card);
                state.putInt("progress", 1);
                return true;
            }
        }
        return false;
    }

    private static net.minecraft.world.entity.LivingEntity findCollectorMob(ServerLevel level, BlockPos pos,
            int range, String card) {
        var box = new net.minecraft.world.phys.AABB(pos).inflate(range);
        if ("SUPREME_SIMPLE_BEE".equals(card)) {
            var list = level.getEntitiesOfClass(net.minecraft.world.entity.animal.bee.Bee.class, box);
            return list.isEmpty() ? null : list.get(0);
        }
        if ("SUPREME_SIMPLE_GOLEM".equals(card)) {
            var list = level.getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, box);
            return list.isEmpty() ? null : list.get(0);
        }
        var list = level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, box);
        return list.isEmpty() ? null : list.get(0);
    }

    private static boolean takeOneOf(CompoundTag state, String sfId) {
        net.minecraft.nbt.ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (!stack.isEmpty() && sfId.equals(com.slimefun.fabric.SlimefunItems.idOf(stack))) {
                stack.shrink(1);
                Electric.writeSlot(inv, i, stack);
                state.put("in", inv);
                return true;
            }
        }
        return false;
    }

    private static final java.util.Set<String> HIVE_MATERIALS = java.util.Set.of(
            "IRON_INGOT", "GOLD_INGOT", "NETHERITE_INGOT", "DIAMOND", "EMERALD", "LAPIS_LAZULI",
            "QUARTZ", "REDSTONE", "COAL",
            "COPPER_INGOT", "TIN_INGOT", "SILVER_INGOT", "ALUMINUM_INGOT", "LEAD_INGOT", "ZINC_INGOT",
            "MAGNESIUM_INGOT", "STEEL_INGOT", "DURALUMIN_INGOT", "BILLON_INGOT", "BRASS_INGOT",
            "ALUMINUM_BRASS_INGOT", "ALUMINUM_BRONZE_INGOT", "CORINTHIAN_BRONZE_INGOT", "SOLDER_INGOT",
            "DAMASCUS_STEEL_INGOT", "HARDENED_METAL_INGOT", "REINFORCED_ALLOY_INGOT", "FERROSILICON",
            "GILDED_IRON", "NICKEL_INGOT", "COBALT_INGOT", "REDSTONE_ALLOY", "SYNTHETIC_DIAMOND",
            "SYNTHETIC_EMERALD", "SYNTHETIC_SAPPHIRE", "CARBONADO");

    private static final java.util.regex.Pattern FUEL_LORE = java.util.regex.Pattern.compile(
            "^Current Fuel Level: (\\d+)/(\\d+)$");

    private static boolean fuelInject(CompoundTag state) {
        ListTag inv = state.getListOrEmpty("in");
        // locate rocket + fuel anywhere in inputs
        int rocketSlot = -1;
        int fuelSlot = -1;
        int fuelNow = 0;
        int fuelMax = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = com.slimefun.fabric.electric.Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) {
                continue;
            }
            String sf = SlimefunItems.idOf(stack);
            if ("CT_MIXED_ROCKET_FUEL".equals(sf)) {
                fuelSlot = i;
            } else if (sf != null && sf.matches("CT_ROCKET_\\d+")) {
                var lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
                if (lore != null) {
                    for (var line : lore.lines()) {
                        var m = FUEL_LORE.matcher(line.getString());
                        if (m.matches()) {
                            fuelNow = Integer.parseInt(m.group(1));
                            fuelMax = Integer.parseInt(m.group(2));
                            rocketSlot = i;
                            break;
                        }
                    }
                }
            }
        }
        if (rocketSlot < 0 || fuelSlot < 0 || fuelNow >= fuelMax) {
            state.putInt("specialProgress", 0);
            return false;
        }
        int progress = state.getIntOr("specialProgress", 0) + 1;
        if (progress < 16) { // 8s at 2 machine ticks/s
            state.putInt("specialProgress", progress);
            return true;
        }
        state.putInt("specialProgress", 0);
        // consume one fuel, add +5 rocket fuel capped at max
        ItemStack fuel = com.slimefun.fabric.electric.Electric.decodeStack(inv.getCompoundOrEmpty(fuelSlot));
        fuel.shrink(1);
        writeSlotDirect(inv, fuelSlot, fuel);
        ItemStack rocket = com.slimefun.fabric.electric.Electric.decodeStack(inv.getCompoundOrEmpty(rocketSlot));
        int newFuel = Math.min(fuelMax, fuelNow + 5);
        var lore = rocket.get(net.minecraft.core.component.DataComponents.LORE);
        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
        for (var line : lore.lines()) {
            String text = line.getString();
            if (FUEL_LORE.matcher(text).matches()) {
                lines.add(net.minecraft.network.chat.Component.literal(
                        "Current Fuel Level: " + newFuel + "/" + fuelMax));
            } else {
                lines.add(line);
            }
        }
        rocket.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(lines));
        writeSlotDirect(inv, rocketSlot, rocket);
        state.put("in", inv);
        return true;
    }

    private static void writeSlotDirect(ListTag inv, int slot, ItemStack stack) {
        while (inv.size() <= slot) {
            inv.add(new CompoundTag());
        }
        if (stack.isEmpty()) {
            inv.set(slot, new CompoundTag());
        } else {
            inv.set(slot, com.slimefun.fabric.electric.Electric.encodeStack(stack));
        }
    }

    private static final java.util.regex.Pattern OXYGEN_LORE = java.util.regex.Pattern.compile(
            "^Oxygen: (\\d+)/(\\d+)$");

    private static boolean oxygenInject(ServerLevel level, String pos, CompoundTag state) {
        // upstream: a leaves block directly above the machine is required
        var center = com.slimefun.fabric.electric.Electric.blockPos(pos);
        var above = level.getBlockState(center.above());
        if (!above.is(net.minecraft.tags.BlockTags.LEAVES)) {
            state.putInt("specialProgress", 0);
            return false;
        }
        ListTag inv = state.getListOrEmpty("in");
        int suitSlot = -1;
        int oxyNow = 0;
        int oxyMax = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = com.slimefun.fabric.electric.Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) {
                continue;
            }
            var lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
            if (lore == null) {
                continue;
            }
            for (var line : lore.lines()) {
                var m = OXYGEN_LORE.matcher(line.getString());
                if (m.matches()) {
                    oxyNow = Integer.parseInt(m.group(1));
                    oxyMax = Integer.parseInt(m.group(2));
                    suitSlot = i;
                    break;
                }
            }
            if (suitSlot >= 0) {
                break;
            }
        }
        if (suitSlot < 0 || oxyNow >= oxyMax) {
            state.putInt("specialProgress", 0);
            return false;
        }
        int progress = state.getIntOr("specialProgress", 0) + 1;
        if (progress < 16) { // 8s at 2 machine ticks/s
            state.putInt("specialProgress", progress);
            return true;
        }
        state.putInt("specialProgress", 0);
        ItemStack suit = com.slimefun.fabric.electric.Electric.decodeStack(inv.getCompoundOrEmpty(suitSlot));
        int newOxy = Math.min(oxyMax, oxyNow + 5);
        var lore = suit.get(net.minecraft.core.component.DataComponents.LORE);
        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
        for (var line : lore.lines()) {
            String text = line.getString();
            if (OXYGEN_LORE.matcher(text).matches()) {
                lines.add(net.minecraft.network.chat.Component.literal("Oxygen: " + newOxy + "/" + oxyMax));
            } else {
                lines.add(line);
            }
        }
        suit.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(lines));
        writeSlotDirect(inv, suitSlot, suit);
        state.put("in", inv);
        return true;
    }

    private static boolean materialHive(CompoundTag state) {
        int progress = state.getIntOr("progress", 0);
        int total = state.getIntOr("hive_total", 0);
        if (progress > 0) {
            if (progress + 1 >= total) {
                String mat = state.getStringOr("hive_material", "");
                ItemStack out = hiveStack(mat);
                if (!out.isEmpty()) give(state, out);
                state.putInt("progress", 0);
                state.putInt("hive_total", 0);
                state.putString("hive_material", "");
            } else {
                state.putInt("progress", progress + 1);
            }
            return true;
        }
        // scan inputs: 64-stack of whitelisted material + bees
        net.minecraft.nbt.ListTag inv = state.getListOrEmpty("in");
        String material = null;
        int beeSimple = 0, beeRobotic = 0, beeAdvanced = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) continue;
            String sid = com.slimefun.fabric.SlimefunItems.idOf(stack);
            String vanilla = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem())
                    .getPath().toUpperCase(java.util.Locale.ROOT);
            String eff = sid != null ? sid : vanilla;
            if (stack.getCount() == 64 && HIVE_MATERIALS.contains(eff)) material = eff;
            if ("DYNATECH_BEE".equals(sid)) beeSimple += stack.getCount();
            if ("DYNATECH_ROBOTIC_BEE".equals(sid)) beeRobotic += stack.getCount();
            if ("DYNATECH_ADVANCED_ROBOTIC_BEE".equals(sid)) beeAdvanced += stack.getCount();
        }
        if (material == null) return false;
        int seconds = 1800;
        seconds -= 2 * beeSimple + 7 * beeRobotic + 11 * beeAdvanced;
        // matching full pairs override to fixed upstream times (strongest wins)
        if (beeAdvanced >= 128) seconds = 300;
        else if (beeRobotic >= 128) seconds = 900;
        else if (beeSimple >= 128) seconds = 1500;
        if (seconds < 1) seconds = 1;
        if (!takeOneOf(state, material)) return false;
        state.putString("hive_material", material);
        state.putInt("hive_total", seconds * 2); // 1 machine tick = 0.5s
        state.putInt("progress", 1);
        return true;
    }

    private static ItemStack hiveStack(String material) {
        if (com.slimefun.fabric.SlimefunItems.get(material) != null) {
            return com.slimefun.fabric.SlimefunItems.stack(material);
        }
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.Identifier.parse(material.toLowerCase(java.util.Locale.ROOT)));
        return item.isPresent() ? new ItemStack(item.get()) : ItemStack.EMPTY;
    }

    /** Upstream DynaTech FurnaceController (external heater): every horizontal
     *  neighbor furnace/blast/smoker with an active recipe is kept burning
     *  forever — burn time reset to 1600 ticks each machine tick. */
    private static boolean externalHeater(ServerLevel level, String pos) {
        BlockPos center = Electric.blockPos(pos);
        boolean any = false;
        int[][] faces = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] f : faces) {
            var rel = center.offset(f[0], 0, f[1]);
            var be = level.getBlockEntity(rel);
            if (be instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity
                    && be instanceof com.slimefun.fabric.mixin.FurnaceLitAccessor accessor) {
                accessor.slimefun$setLitTimeRemaining(1600);
                accessor.slimefun$setLitTotalTime(1600);
                any = true;
            }
        }
        return any;
    }

    /** Upstream Cultivation GardenCloche: a plant seed sits in the input (never
     *  consumed); each tick with sufficient charge, rolls the plant's growth rate
     *  and on success produces one rolled harvest drop. */
    private static boolean gardenCloche(ServerLevel level, CompoundTag state) {
        net.minecraft.nbt.ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            String sfId = com.slimefun.fabric.SlimefunItems.idOf(stack);
            if (sfId == null) {
                continue;
            }
            double rate = com.slimefun.fabric.CultivationMechanics.plantGrowthRate(sfId);
            if (rate <= 0) {
                continue;
            }
            if (level.getRandom().nextDouble() >= rate) {
                return true;
            }
            ItemStack produce = com.slimefun.fabric.CultivationMechanics.rollPlantProduce(sfId, level.getRandom());
            if (produce != null) {
                give(state, produce);
            }
            return true;
        }
        return false;
    }

    private static boolean recycler(CompoundTag state) {
        int progress = state.getIntOr("progress", 0);
        if (progress < 0) return false;
        if (progress >= 10) {
            give(state, com.slimefun.fabric.SlimefunItems.stack("SCRAP"));
            state.putInt("progress", -1);
            return true;
        }
        if (progress > 0) {
            state.putInt("progress", progress + 1);
            return true;
        }
        // start: consume any one input item
        net.minecraft.nbt.ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (!stack.isEmpty()) {
                stack.shrink(1);
                Electric.writeSlot(inv, i, stack);
                state.put("in", inv);
                state.putInt("progress", 1);
                return true;
            }
        }
        return false;
    }

    private static boolean massFabricate(CompoundTag state) {
        int progress = state.getIntOr("progress", 0);
        if (progress >= 200) {
            give(state, com.slimefun.fabric.SlimefunItems.stack("UU_MATTER"));
            state.putInt("progress", 0);
            return true;
        }
        // upstream consumes one scrap per progress tick including the first
        if (!takeOneOf(state, "SCRAP")) return false;
        state.putInt("progress", progress + 1);
        return true;
    }

    private static boolean suitUpgrade(CompoundTag state) {
        net.minecraft.nbt.ListTag inv = state.getListOrEmpty("in");
        int suitSlot = -1, upgradeSlot = -1;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) continue;
            String sid = com.slimefun.fabric.SlimefunItems.idOf(stack);
            if (sid == null) continue;
            if (suitSlot < 0 && sid.startsWith("GF_SPACE_SUIT")) {
                suitSlot = i;
            } else if (upgradeSlot < 0 && sid.endsWith("_UPGRADE")) {
                upgradeSlot = i;
            }
        }
        if (suitSlot < 0 || upgradeSlot < 0) return false;
        ItemStack suit = Electric.decodeStack(inv.getCompoundOrEmpty(suitSlot)).copy();
        ItemStack upgrade = Electric.decodeStack(inv.getCompoundOrEmpty(upgradeSlot));
        if (!com.slimefun.fabric.GalactifunMechanics.installUpgrade(suit, upgrade)) return false;
        upgrade.shrink(1);
        Electric.writeSlot(inv, upgradeSlot, upgrade);
        // consume the suit input and emit the upgraded copy
        Electric.writeSlot(inv, suitSlot, ItemStack.EMPTY);
        state.put("in", inv);
        give(state, suit);
        return true;
    }

    private static boolean oxygenFill(ServerLevel level, String pos, CompoundTag state) {
        // upstream OxygenFiller.tick: no operation unsealed on worlds whose
        // atmosphere requires oxygen tanks
        String dim = pos.split(";")[0];
        var planet = com.slimefun.fabric.GalactifunSpace.planetForDim(dim);
        if (planet != null && planet.oxygenRequired()) {
            String[] parts = pos.split(";");
            if (!com.slimefun.fabric.GalactifunSpace.oxygenSealedAt(level.getServer(), dim,
                    Long.parseLong(parts[1]), Long.parseLong(parts[2]), Long.parseLong(parts[3]))) {
                return false;
            }
        }
        net.minecraft.nbt.ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) continue;
            String sid = com.slimefun.fabric.SlimefunItems.idOf(stack);
            if (sid == null || !sid.startsWith("GF_SPACE_SUIT")) continue;
            int cur = com.slimefun.fabric.GalactifunMechanics.oxygen(stack);
            int next = com.slimefun.fabric.GalactifunMechanics.setOxygen(stack, cur + 1);
            if (next == 0 && cur == 0) continue; // piece carries no oxygen line (non-chest)
            if (next <= cur && cur > 0) {
                // already at capacity: move to output
                Electric.writeSlot(inv, i, ItemStack.EMPTY);
                state.put("in", inv);
                give(state, stack);
                return true;
            }
            Electric.writeSlot(inv, i, stack);
            state.put("in", inv);
            return true;
        }
        return false;
    }

    private static boolean materialGenerate(CompoundTag state, ItemStack unit, int speed) {
        ItemStack out = unit.copy();
        out.setCount(Math.max(1, speed));
        if (!fitsInOutputs(state, out)) return false;
        give(state, out);
        return true;
    }

    private static boolean fitsInOutputs(CompoundTag state, ItemStack stack) {
        net.minecraft.nbt.ListTag out = state.getListOrEmpty("out");
        int room = 0;
        for (int i = 0; i < 6; i++) {
            ItemStack cur = i < out.size() ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty()) {
                room += stack.getMaxStackSize();
            } else if (ItemStack.isSameItemSameComponents(cur, stack)) {
                room += cur.getMaxStackSize() - cur.getCount();
            }
        }
        return room >= stack.getCount();
    }

    private static boolean ionSeparate(CompoundTag state) {
        if (!takeOneOf(state, "MONAZITE")) return false;
        String[] results = {"HOLMIUM_INGOT", "ERBIUM_INGOT", "YTTERBIUM_INGOT"};
        String pick = results[new java.util.Random().nextInt(results.length)];
        give(state, com.slimefun.fabric.SlimefunItems.stack(pick));
        return true;
    }

    // InfinityExpansion SingularityConstructor / InfinityConstructor (upstream-verified):
    // whitelisted input materials accumulate into a progress counter at machine speed
    // (1 item/tick for the constructor, 64/tick for the infinity constructor); at the
    // upstream total one singularity is produced. Partial progress persists in machine
    // state (upstream refunds it on break — not yet ported, documented deviation).
    private static final java.util.Map<String, Object[]> SINGULARITY_INPUTS = new java.util.HashMap<>();
    static {
        addSingularity("COPPER_INGOT", "COPPER_SINGULARITY", 3000);
        addSingularity("ZINC_INGOT", "ZINC_SINGULARITY", 3000);
        addSingularity("TIN_INGOT", "TIN_SINGULARITY", 3000);
        addSingularity("ALUMINUM_INGOT", "ALUMINUM_SINGULARITY", 3000);
        addSingularity("SILVER_INGOT", "SILVER_SINGULARITY", 3000);
        addSingularity("MAGNESIUM_INGOT", "MAGNESIUM_SINGULARITY", 3000);
        addSingularity("LEAD_INGOT", "LEAD_SINGULARITY", 3000);
        addSingularity("v:GOLD_INGOT", "GOLD_SINGULARITY", 2000);
        addSingularity("v:IRON_INGOT", "IRON_SINGULARITY", 2000);
        addSingularity("v:DIAMOND", "DIAMOND_SINGULARITY", 500);
        addSingularity("v:EMERALD", "EMERALD_SINGULARITY", 500);
        addSingularity("v:NETHERITE_INGOT", "NETHERITE_SINGULARITY", 200);
        addSingularity("v:COAL", "COAL_SINGULARITY", 1500);
        addSingularity("v:REDSTONE", "REDSTONE_SINGULARITY", 1500);
        addSingularity("v:LAPIS_LAZULI", "LAPIS_SINGULARITY", 1500);
        addSingularity("v:QUARTZ", "QUARTZ_SINGULARITY", 1500);
        addSingularity("INFINITE_INGOT", "INFINITY_SINGULARITY", 100);
    }

    private static void addSingularity(String input, String output, int amount) {
        SINGULARITY_INPUTS.put(input, new Object[]{output, amount});
    }

    private static final java.util.Map<String, Integer> NUCLEAR_FUELS = java.util.Map.of(
            "TINY_URANIUM", 3, "SMALL_URANIUM", 36, "URANIUM", 160,
            "NEPTUNIUM", 320, "PLUTONIUM", 480, "BOOSTED_URANIUM", 720);

    private static boolean nuclearSmelt(ServerLevel level, CompoundTag state) {
        int fuel = state.getIntOr("nuclear_fuel", 0);
        net.minecraft.nbt.ListTag inv = state.getListOrEmpty("in");
        if (fuel < 1) {
            for (int i = 0; i < inv.size(); i++) {
                ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
                if (stack.isEmpty()) continue;
                String sid = com.slimefun.fabric.SlimefunItems.idOf(stack);
                Integer value = sid == null ? null : NUCLEAR_FUELS.get(sid);
                if (value == null) continue;
                stack.shrink(1);
                Electric.writeSlot(inv, i, stack);
                state.put("in", inv);
                fuel = value;
                break;
            }
            if (fuel < 1) return false;
        }
        // find a smeltable input (not a fuel item)
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) continue;
            String sid = com.slimefun.fabric.SlimefunItems.idOf(stack);
            if (sid != null && NUCLEAR_FUELS.containsKey(sid) && fuel >= 1) {
                // fuel items are not smelting input; skip unless nothing else — upstream has
                // separate slots; our shared input approximation treats non-fuel items only.
                continue;
            }
            var input = new net.minecraft.world.item.crafting.SingleRecipeInput(stack.copyWithCount(1));
            var recipe = level.getServer().getRecipeManager()
                    .getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMELTING, input, level);
            if (recipe.isEmpty()) continue;
            ItemStack result = recipe.get().value().assemble(input);
            if (result.isEmpty()) continue;
            stack.shrink(1);
            Electric.writeSlot(inv, i, stack);
            state.put("in", inv);
            give(state, result);
            fuel--;
            state.putInt("nuclear_fuel", fuel);
            return true;
        }
        state.putInt("nuclear_fuel", fuel);
        return false;
    }

    private static boolean bookCopy(CompoundTag state) {
        net.minecraft.nbt.ListTag inv = state.getListOrEmpty("in");
        ItemStack first = ItemStack.EMPTY, second = ItemStack.EMPTY;
        int firstSlot = -1, secondSlot = -1;
        for (int i = 0; i < inv.size() && (first.isEmpty() || second.isEmpty()); i++) {
            ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) continue;
            if (first.isEmpty()) {
                first = stack;
                firstSlot = i;
            } else {
                second = stack;
                secondSlot = i;
            }
        }
        if (first.isEmpty() || second.isEmpty()) return false;
        ItemStack source, target;
        if (first.is(Items.WRITABLE_BOOK) && second.is(Items.WRITABLE_BOOK)) {
            source = first;
            target = second;
        } else if (first.is(Items.WRITTEN_BOOK) && second.is(Items.WRITABLE_BOOK)) {
            source = first;
            target = second;
        } else if (first.is(Items.WRITABLE_BOOK) && second.is(Items.WRITTEN_BOOK)) {
            source = second;
            target = first;
        } else return false;
        var writable = source.get(net.minecraft.core.component.DataComponents.WRITABLE_BOOK_CONTENT);
        var written = source.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
        var pages = new java.util.ArrayList<net.minecraft.server.network.Filterable<String>>();
        if (writable != null) {
            pages.addAll(writable.pages());
        } else if (written != null) {
            written.getPages(false).forEach(c -> pages.add(
                    net.minecraft.server.network.Filterable.passThrough(c.getString())));
        }
        if (pages.isEmpty()) return false;
        int seconds = pages.size() * 4;
        int progress = state.getIntOr("copy_progress", 0) + 1;
        if (progress < seconds * 2) {
            state.putInt("copy_progress", progress);
            return true;
        }
        state.putInt("copy_progress", 0);
        ItemStack copy = target.copyWithCount(1);
        copy.set(net.minecraft.core.component.DataComponents.WRITABLE_BOOK_CONTENT,
                new net.minecraft.world.item.component.WritableBookContent(java.util.List.copyOf(pages)));
        target.shrink(1);
        Electric.writeSlot(inv, target == first ? firstSlot : secondSlot, target);
        state.put("in", inv);
        give(state, copy);
        return true;
    }

    private static final java.util.Map<String, java.util.List<Object[]>> ORECHID_ORES = java.util.Map.of(
            "STONE", java.util.List.of(
                    new Object[] {"COAL_ORE", 3}, new Object[] {"IRON_ORE", 2}, new Object[] {"GOLD_ORE", 2},
                    new Object[] {"COPPER_ORE", 3}, new Object[] {"LAPIS_ORE", 3}, new Object[] {"REDSTONE_ORE", 3},
                    new Object[] {"DIAMOND_ORE", 1}, new Object[] {"EMERALD_ORE", 1}),
            "NETHERRACK", java.util.List.of(
                    new Object[] {"NETHER_QUARTZ_ORE", 3}, new Object[] {"NETHER_GOLD_ORE", 3},
                    new Object[] {"ANCIENT_DEBRIS", 3}, new Object[] {"BASALT", 5}, new Object[] {"BLACKSTONE", 5}),
            "DEEPSLATE", java.util.List.of(
                    new Object[] {"DEEPSLATE_COAL_ORE", 3}, new Object[] {"DEEPSLATE_IRON_ORE", 2},
                    new Object[] {"DEEPSLATE_GOLD_ORE", 2}, new Object[] {"DEEPSLATE_COPPER_ORE", 3},
                    new Object[] {"DEEPSLATE_LAPIS_ORE", 3}, new Object[] {"DEEPSLATE_REDSTONE_ORE", 3},
                    new Object[] {"DEEPSLATE_DIAMOND_ORE", 1}, new Object[] {"DEEPSLATE_EMERALD_ORE", 1}));

    private static boolean orechid(ServerLevel level, String pos, CompoundTag state) {
        // upstream gate: DynaTech tick interval % 10 — the slimefun machine tick is 0.5s,
        // so one conversion pass every 10 machine ticks (5s).
        int counter = state.getIntOr("orechid_ticks", 0) + 1;
        if (counter < 10) {
            state.putInt("orechid_ticks", counter);
            return true;
        }
        state.putInt("orechid_ticks", 0);
        BlockPos p = Electric.blockPos(pos);
        boolean any = false;
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos rel = p.offset(dx, 0, dz);
                BlockState bs = level.getBlockState(rel);
                String blockId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(bs.getBlock()).getPath()
                        .toUpperCase();
                java.util.List<Object[]> entries = ORECHID_ORES.get(blockId);
                if (entries == null) continue;
                int total = 0;
                for (Object[] e : entries) total += (int) e[1];
                int roll = random.nextInt(total);
                String picked = entries.get(entries.size() - 1)[0].toString();
                for (Object[] e : entries) {
                    roll -= (int) e[1];
                    if (roll < 0) {
                        picked = e[0].toString();
                        break;
                    }
                }
                var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                        net.minecraft.resources.Identifier.withDefaultNamespace(picked.toLowerCase()));
                if (block == null || block == net.minecraft.world.level.block.Blocks.AIR) continue;
                level.setBlock(rel, block.defaultBlockState(), 3);
                any = true;
            }
        }
        return any;
    }

    private static boolean singularityConstruct(CompoundTag state, String id) {
        int speed = "INFINITY_CONSTRUCTOR".equals(id) ? 64 : 1;
        String active = state.getStringOr("material", "");
        int progress = state.getIntOr("built", 0);
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = com.slimefun.fabric.electric.Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) continue;
            String sid = com.slimefun.fabric.SlimefunItems.idOf(stack);
            String key = sid != null ? sid : "v:" + stack.getItem().toString().replace("minecraft:", "").toUpperCase();
            Object[] recipe = SINGULARITY_INPUTS.get(key);
            if (recipe == null) continue;
            if (!active.isEmpty() && !active.equals(key)) continue; // one input type at a time
            int total = (int) recipe[1];
            int take = Math.min(speed, Math.min(stack.getCount(), total - progress));
            if (take <= 0) continue;
            stack.shrink(take);
            com.slimefun.fabric.electric.Electric.writeSlot(inv, i, stack);
            state.put("in", inv);
            progress += take;
            state.putString("material", key);
            state.putInt("built", progress);
            state.putInt("required", total);
            if (progress >= total) {
                give(state, com.slimefun.fabric.SlimefunItems.stack((String) recipe[0]));
                state.putInt("built", 0);
                state.remove("material");
            }
            return true;
        }
        return false;
    }

    private static boolean miniReduce(CompoundTag state) {
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = com.slimefun.fabric.electric.Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) continue;
            String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            String mini = path.toUpperCase(java.util.Locale.ROOT) + "MINIBLOCK";
            if (com.slimefun.fabric.SlimefunItems.stack(mini).isEmpty()) continue;
            stack.shrink(1);
            com.slimefun.fabric.electric.Electric.writeSlot(inv, i, stack);
            state.put("in", inv);
            give(state, com.slimefun.fabric.SlimefunItems.stack(mini));
            return true;
        }
        return false;
    }

    private static boolean miniExpand(CompoundTag state) {
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = com.slimefun.fabric.electric.Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) continue;
            String sid = com.slimefun.fabric.SlimefunItems.idOf(stack);
            if (sid == null || !sid.endsWith("MINIBLOCK")) continue;
            String blockPath = sid.substring(0, sid.length() - "MINIBLOCK".length()).toLowerCase(java.util.Locale.ROOT);
            var blockItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.Identifier.parse(blockPath));
            if (blockItem.isEmpty()) continue;
            stack.shrink(1);
            com.slimefun.fabric.electric.Electric.writeSlot(inv, i, stack);
            state.put("in", inv);
            give(state, new ItemStack(blockItem.get()));
            return true;
        }
        return false;
    }

    private static boolean dustFabricate(CompoundTag state) {
        ItemStack in = take(state, s -> s.is(Items.COBBLESTONE) || s.is(Items.ANDESITE)
                || s.is(Items.DIORITE) || s.is(Items.GRANITE), 1);
        if (in.isEmpty()) return false;
        String dust = WASHER_DUSTS[java.util.concurrent.ThreadLocalRandom.current().nextInt(WASHER_DUSTS.length)];
        give(state, SlimefunItems.get(dust) != null ? SlimefunItems.stack(dust) : new ItemStack(Items.FLINT));
        return true;
    }
}
