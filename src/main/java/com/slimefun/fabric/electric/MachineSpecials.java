package com.slimefun.fabric.electric;

import com.slimefun.fabric.SlimefunItems;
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
final class MachineSpecials {

    /**
     * Machine classes whose upstream implementation overrides recipe handling
     * (custom findNextRecipe or a non-AContainer ticker). For these, upstream
     * never uses the recipe table operationally - type-tagged recipes in the
     * data are guide display entries only, e.g. OilPump.getDisplayRecipes().
     */
    static boolean handles(String kind) {
        return switch (kind) {
            case "ElectricFurnace", "ElectricGoldPan", "ElectricDustWasher", "AutoDrier",
                    "AutoEnchanter", "AutoDisenchanter", "BookBinder", "AutoAnvil", "OilPump",
                    "GEOMiner", "AutoCrafter", "VanillaAutoCrafter", "EnhancedAutoCrafter",
                    "ArmorAutoCrafter", "ProduceCollector", "IronGolemAssembler", "WitherAssembler",
                    "ChargingBench", "GPSTransmitter", "CropGrowthAccelerator", "FluidPump",
                    "ExpCollector", "TreeGrowthAccelerator", "AnimalGrowthAccelerator",
                    "AutoBreeder", "AutoBrewer" -> true;
            default -> false;
        };
    }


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
    static boolean tick(com.slimefun.fabric.SlimefunStorage storage, ServerLevel level, String pos, String id,
            Electric.MachineCfg cfg, CompoundTag state, boolean charged) {
        String kind = Electric.classOf(id);
        // SF4: the oil pump's recipe-search - including the anti-lag bucket
        // eject when the chunk is dry - runs even without charge.
        if ("OilPump".equals(kind)) {
            return oilPumpOp(state, level, pos, charged);
        }
        if ("GEOMiner".equals(kind)) {
            return geoMineOp(state, cfg.speed(), level, pos, charged);
        }
        // SF4 GPSTransmitter: online exactly on ticks where charge covers the
        // consumption (updateTransmitter owner online/offline every tick).
        if ("GPSTransmitter".equals(kind)) {
            state.putBoolean("powered", charged);
            return charged;
        }
        // SF4: with insufficient charge, in-progress operations pause and
        // action-driven machines simply do not act; nothing else happens.
        if (!charged) {
            return false;
        }
        return switch (kind) {
            case "ElectricFurnace" -> furnace(level, state, cfg.speed());
            case "ElectricGoldPan" -> panOp(state, cfg.speed());
            case "ElectricDustWasher" -> dustWashOp(state, cfg.speed());
            case "AutoDrier" -> drierHasWork(state)
                    && runTimedTotal(state, Math.max(1, 12 / cfg.speed()), () -> drier(state));
            case "AutoEnchanter" -> enchantOp(state, true, cfg.speed());
            case "AutoDisenchanter" -> enchantOp(state, false, cfg.speed());
            case "BookBinder" -> bookBindOp(state, cfg.speed());
            case "AutoAnvil" -> anvilHasWork(state) && runTimed(state, 30, () -> autoAnvil(state, id.endsWith("_2") ? 25 : 10));
            case "AutoCrafter", "VanillaAutoCrafter", "EnhancedAutoCrafter",
                    "ArmorAutoCrafter" -> AutoCrafters.tick(storage, level, pos, id, state);
            case "ProduceCollector" -> produceReady(level, pos, state)
                    && runTimed(state, 5, () -> produceCollect(level, pos, state));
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
            case "CropGrowthAccelerator" -> cropAccelerate(level, pos, state, id);
            case "FluidPump" -> fluidPump(level, pos, state);
            case "ExpCollector" -> expCollector(level, pos, state);
            case "TreeGrowthAccelerator" -> treeGrowth(level, pos, state);
            case "AnimalGrowthAccelerator" -> animalGrowth(level, pos, state);
            case "AutoBreeder" -> autoBreed(level, pos, state);
            case "AutoBrewer" -> brewHasWork(level, state) && runTimed(state, 30, () -> brew(level, state));
            default -> false;
        };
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
        // bucket fill
        if (!take(state, s -> s.is(Items.BUCKET), 1).isEmpty()) {
            ItemStack filled = lava ? new ItemStack(Items.LAVA_BUCKET)
                    : new ItemStack(Items.WATER_BUCKET);
            give(state, filled);
            drainFluid(level, p.below(), below, false);
            return true;
        }
        // bottle fill (water only)
        if (water && !take(state, s -> s.is(Items.GLASS_BOTTLE), 1).isEmpty()) {
            ItemStack bottle = new ItemStack(Items.POTION);
            bottle.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                    net.minecraft.world.item.alchemy.PotionContents.EMPTY
                            .withPotion(net.minecraft.core.Holder.direct(
                                    net.minecraft.world.item.alchemy.Potions.WATER.value())));
            give(state, bottle);
            if (level.getRandom().nextInt(100) < 30) {
                drainFluid(level, p.below(), below, true);
            }
            return true;
        }
        return false;
    }

    private static void drainFluid(ServerLevel level, BlockPos first, BlockState type, boolean bottle) {
        if (type.is(net.minecraft.world.level.block.Blocks.WATER)
                || type.is(net.minecraft.world.level.block.Blocks.BUBBLE_COLUMN)) {
            if (type.getFluidState().isSource()) {
                level.setBlock(first, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
            return;
        }
        // Lava: scan a vein of matching fluid for a source block (range 4).
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        java.util.Deque<BlockPos> queue = new java.util.ArrayDeque<>();
        queue.add(first);
        seen.add(first);
        BlockPos last = null;
        while (!queue.isEmpty() && seen.size() < 4) {
            BlockPos p = queue.poll();
            BlockState s = level.getBlockState(p);
            if (s.getBlock() != type.getBlock()) {
                continue;
            }
            if (s.getFluidState().isSource()) {
                last = p;
            }
            for (BlockPos n : new BlockPos[] {
                    p.north(), p.south(), p.east(), p.west(), p.above(), p.below()}) {
                if (seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        if (last != null) {
            level.setBlock(last, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        }
    }

    /** ExpCollector: absorbs one XP orb per tick, stores exp, produces filled flasks. */
    private static boolean expCollector(ServerLevel level, String pos, CompoundTag state) {
        BlockPos p = Electric.blockPos(pos);
        // SF4 ExpCollector: at most one orb per tick. Flask production runs only
        // when an orb is absorbed and converts the PRE-absorb stored experience:
        // one 10-point flask per started 10xp chunk (rounding up), each produced
        // only while it fits the output - the unconverted remainder is kept.
        for (net.minecraft.world.entity.ExperienceOrb orb : level.getEntitiesOfClass(
                net.minecraft.world.entity.ExperienceOrb.class, new AABB(p).inflate(4.0))) {
            int storedBefore = state.getIntOr("stored_exp", 0);
            int total = storedBefore + orb.getValue();
            orb.discard();
            int withdrawn = 0;
            ItemStack flask = SlimefunItems.get("FILLED_FLASK_OF_KNOWLEDGE") != null
                    ? SlimefunItems.stack("FILLED_FLASK_OF_KNOWLEDGE") : ItemStack.EMPTY;
            for (int lvl = 0; lvl < storedBefore; lvl += 10) {
                if (!flask.isEmpty() && fitsOut(state, flask)) {
                    give(state, flask.copy());
                    withdrawn += 10;
                } else {
                    break;
                }
            }
            state.putInt("stored_exp", total - withdrawn);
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

    // SF4 accelerators match exactly the base SlimefunItems.FERTILIZER /
    // ORGANIC_FOOD items; the crop-specific variants (FERTILIZER_APPLE etc.)
    // are inputs for other machines and are NOT accepted upstream.
    private static boolean isFertilizer(ItemStack s) {
        return "FERTILIZER".equals(SlimefunItems.idOf(s));
    }

    private static boolean isOrganicFood(ItemStack s) {
        return "ORGANIC_FOOD".equals(SlimefunItems.idOf(s));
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
    /**
     * SF4 CraftingOperation counting in machine ticks directly (no seconds
     * doubling): GEOMiner uses PROCESSING_TIME = 14 ticks and speeds progress
     * by adding the machine speed per tick.
     */
    /** Raw stored geo supply: -1 when the chunk was never GEO-scanned. */
    private static int rawGeo(ServerLevel level, BlockPos p, String resource) {
        String dim = level.dimension().identifier().toString();
        return com.slimefun.fabric.SlimefunStorage.get(level.getServer())
                .geoSupply(dim, p.getX() >> 4, p.getZ() >> 4, resource);
    }

    /** True when the output slots can hold the stack (upstream inv.fits check). */
    private static boolean fitsOutput(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        int room = 0;
        for (int i = 0; i < 6; i++) {
            ItemStack cur = i < out.size() ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty()) {
                return true;
            }
            if (ItemStack.isSameItemSameComponents(cur, stack) && cur.getCount() < cur.getMaxStackSize()) {
                room += cur.getMaxStackSize() - cur.getCount();
            }
        }
        return room >= stack.getCount();
    }

    /**
     * SF4 GEOMiner: requires the chunk to be GEO-scanned (unscanned chunks show
     * "GEO-Scan required" and never mine - there is no lazy generation upstream).
     * The first geo-miner resource in registry order with supply left starts a
     * 14-tick operation and is decremented AT START; progress advances by the
     * machine speed per charged tick and pauses when charge runs short.
     */
    private static boolean geoMineOp(CompoundTag state, int speed, ServerLevel level, String pos, boolean charged) {
        BlockPos p = Electric.blockPos(pos);
        if (!state.getBooleanOr("mining", false)) {
            for (var res : com.slimefun.fabric.gps.GeoResources.all().values()) {
                if (!res.geoMiner()) {
                    continue;
                }
                int stored = rawGeo(level, p, res.key());
                if (stored < 0) {
                    return false; // upstream: GEO-Scan required
                }
                if (stored > 0) {
                    ItemStack out = SlimefunItems.get(res.itemId()) != null
                            ? SlimefunItems.stack(res.itemId())
                            : new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM
                                    .getValue(net.minecraft.resources.Identifier.parse(res.itemId())));
                    if (!fitsOutput(state, out)) {
                        return false; // upstream silently idles when outputs are full
                    }
                    if (!com.slimefun.fabric.gps.GeoResources.consume(level, p, res.key(), 1)) {
                        return false;
                    }
                    state.putBoolean("mining", true);
                    state.putString("mining_res", res.key());
                    state.putInt("progress", 0);
                    return charged;
                }
            }
            return false; // upstream: "Finished" - nothing left to mine
        }
        if (!charged) {
            return false; // upstream: operation pauses while charge is short
        }
        int progress = state.getIntOr("progress", 0) + speed;
        if (progress >= 14) { // upstream PROCESSING_TIME
            state.putInt("progress", 0);
            state.putBoolean("mining", false);
            geoMineProduce(level, pos, state);
        } else {
            state.putInt("progress", progress);
        }
        return true;
    }

    /**
     * SF4 ElectricGoldPan: gravel-class inputs take 3 / speed seconds, nether
     * (soul sand) inputs 4 / speed seconds, integer-divided in seconds before
     * doubling into machine ticks.
     */
    private static boolean panOp(CompoundTag state, int speed) {
        int seconds = panSeconds(state);
        if (seconds < 0) {
            state.putInt("progress", 0);
            return false;
        }
        int need = Math.max(1, (seconds / speed) * 2);
        int progress = state.getIntOr("progress", 0) + 1;
        if (progress >= need) {
            state.putInt("progress", 0);
            pan(state);
        } else {
            state.putInt("progress", progress);
        }
        return true;
    }

    private static int panSeconds(CompoundTag state) {
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (s.is(Items.GRAVEL)) {
                return 3;
            }
            if (s.is(Items.SOUL_SAND)) {
                return 4;
            }
        }
        return -1;
    }

    /**
     * SF4 ElectricDustWasher: every recipe takes 4 / speed seconds, integer
     * division in seconds before doubling into machine ticks.
     */
    private static boolean dustWashOp(CompoundTag state, int speed) {
        if (!hasWashableInput(state)) {
            state.putInt("progress", 0);
            return false;
        }
        int need = Math.max(1, (4 / speed) * 2);
        int progress = state.getIntOr("progress", 0) + 1;
        if (progress >= need) {
            state.putInt("progress", 0);
            dustWash(state);
        } else {
            state.putInt("progress", progress);
        }
        return true;
    }

    private static boolean hasWashableInput(CompoundTag state) {
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (s.isEmpty()) {
                continue;
            }
            String id = SlimefunItems.idOf(s);
            if ("SIFTED_ORE".equals(id) || "PULVERIZED_ORE".equals(id) || s.is(Items.SAND)) {
                return true;
            }
        }
        return false;
    }

    /**
     * SF4 OilPump only operates (and draws power) when an empty bucket is in
     * the input, oil supplies remain in the chunk, and the output fits. When
     * the chunk runs dry the bucket is moved to the output slots so the pump
     * does not stall-scan every tick (upstream anti-lag measure).
     */
    private static boolean oilPumpOp(CompoundTag state, ServerLevel level, String pos, boolean charged) {
        if (SlimefunItems.get("BUCKET_OF_OIL") == null) {
            state.putInt("progress", 0);
            return false;
        }
        if (!state.getBooleanOr("pumping", false)) {
            // SF4 findNextRecipe: runs regardless of charge. With an empty
            // bucket in the input and oil in the chunk, the bucket is consumed
            // and the supply decremented when the operation STARTS; when the
            // chunk is dry the bucket is moved to the output slots so the pump
            // does not re-scan every tick (upstream anti-lag measure).
            boolean hasBucket = false;
            ListTag inv = state.getListOrEmpty("in");
            for (int i = 0; i < inv.size(); i++) {
                if (Electric.decodeStack(inv.getCompoundOrEmpty(i)).is(Items.BUCKET)) {
                    hasBucket = true;
                    break;
                }
            }
            if (!hasBucket) {
                state.putInt("progress", 0);
                return false;
            }
            BlockPos p = Electric.blockPos(pos);
            if (rawGeo(level, p, "oil") <= 0) {
                ItemStack taken = take(state, s -> s.is(Items.BUCKET), 1);
                if (!taken.isEmpty()) {
                    give(state, taken);
                }
                state.putInt("progress", 0);
                return false;
            }
            if (!com.slimefun.fabric.gps.GeoResources.consume(level, p, "oil", 1)) {
                return false;
            }
            take(state, s -> s.is(Items.BUCKET), 1);
            state.putBoolean("pumping", true);
            state.putInt("progress", 0);
            return charged;
        }
        if (!charged) {
            return false; // SF4: the operation pauses while charge is short
        }
        int progress = state.getIntOr("progress", 0) + 1;
        if (progress >= 52) { // upstream MachineRecipe(26 seconds) doubled to ticks
            state.putInt("progress", 0);
            state.putBoolean("pumping", false);
            give(state, SlimefunItems.stack("BUCKET_OF_OIL"));
        } else {
            state.putInt("progress", progress);
        }
        return true;
    }

    /** SF4 AutoAnvil operates only with a damaged damageable item plus duct tape. */
    private static boolean anvilHasWork(CompoundTag state) {
        ListTag inv = state.getListOrEmpty("in");
        boolean tape = false, damaged = false;
        for (int i = 0; i < inv.size() && i < 2; i++) {
            ItemStack st = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (st.isEmpty()) {
                continue;
            }
            if ("DUCT_TAPE".equals(com.slimefun.fabric.SlimefunItems.idOf(st))) {
                tape = true;
            } else if (st.getMaxDamage() > 0 && st.getDamageValue() > 0) {
                damaged = true;
            }
        }
        if (!tape || !damaged) {
            return false;
        }
        // SF4 AutoAnvil.findNextRecipe: the operation never starts unless the
        // repaired item fits the output slots. Repaired items are damageable
        // and unstackable, so fitting means one empty output slot.
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            if (i >= out.size() || Electric.decodeStack(out.getCompoundOrEmpty(i)).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** SF4 table-recipe machines idle when no input matches a recipe. */
    private static boolean drierHasWork(CompoundTag state) {
        for (ItemStack s : inputs(state)) {
            String key = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().toUpperCase();
            if (DRIER.containsKey(key)
                    || s.is(net.minecraft.tags.ItemTags.SAPLINGS)
                    || s.is(net.minecraft.tags.ItemTags.LEAVES)) {
                return true;
            }
        }
        return false;
    }

    /**
     * SF4 AutoBrewer only operates with exactly one potion and one reagent
     * that produces a valid brewing output.
     */
    private static boolean brewHasWork(ServerLevel level, CompoundTag state) {
        List<ItemStack> ins = inputs(state);
        if (ins.size() < 2) {
            return false;
        }
        ItemStack a = ins.get(0);
        ItemStack b = ins.get(1);
        boolean aPotion = a.is(Items.POTION) || a.is(Items.SPLASH_POTION) || a.is(Items.LINGERING_POTION);
        boolean bPotion = b.is(Items.POTION) || b.is(Items.SPLASH_POTION) || b.is(Items.LINGERING_POTION);
        // SF4 AutoBrewer.findNextRecipe: two potions never start an operation
        // (the "ingredient" potion always carries meta and is rejected), and
        // two plain ingredients are not brewable either.
        if (aPotion == bPotion) {
            return false;
        }
        ItemStack potion = aPotion ? a : b;
        ItemStack ingredient = aPotion ? b : a;
        if (SlimefunItems.idOf(ingredient) != null || !ingredient.getComponentsPatch().isEmpty()) {
            return false;
        }
        return level.getServer().getRecipeManager().getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.BREWING,
                new net.minecraft.world.item.crafting.BrewingInput(potion, ingredient), level).isPresent();
    }

    /** Progress in exact machine ticks, +1 per tick (SF4 table-recipe style). */
    private static boolean runTimedTotal(CompoundTag state, int totalTicks, Runnable op) {
        int progress = state.getIntOr("progress", 0) + 1;
        if (progress >= totalTicks) {
            state.putInt("progress", 0);
            op.run();
        } else {
            state.putInt("progress", progress);
        }
        return true;
    }

    private static boolean runTimed(CompoundTag state, int seconds, Runnable op) {
        int progress = state.getIntOr("progress", 0) + 1;
        if (progress >= seconds * 2) { // machine ticks are 0.5s apart
            state.putInt("progress", 0);
            op.run();
        } else {
            state.putInt("progress", progress);
        }
        return true; // counts as busy; pulls energy each tick like SF4
    }

    private static List<ItemStack> inputs(CompoundTag state) {
        return state.getListOrEmpty("in").stream()
                .map(t -> Electric.decodeStack((CompoundTag) t))
                .filter(s -> !s.isEmpty())
                .toList();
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
                    || (ItemStack.isSameItemSameComponents(cur, stack)
                            && cur.getCount() + stack.getCount() <= cur.getMaxStackSize())) {
                ItemStack merged = cur.isEmpty() ? stack : cur.copy();
                if (!cur.isEmpty()) {
                    merged.grow(stack.getCount());
                }
                write(out, i, merged, state, "out");
                return;
            }
        }
    }

    private static void write(ListTag inv, int i, ItemStack stack, CompoundTag state, String key) {
        while (inv.size() <= i) {
            inv.add(new CompoundTag());
        }
        inv.set(i, Electric.encodeStack(stack));
        state.put(key, inv);
    }

    // ---------------- machines ----------------

    private static boolean furnace(ServerLevel level, CompoundTag state, int speed) {
        List<ItemStack> ins = inputs(state);
        var rm = level.getServer().getRecipeManager();
        for (ItemStack in : ins) {
            var found = rm.getRecipeFor(
                    net.minecraft.world.item.crafting.RecipeType.SMELTING,
                    new net.minecraft.world.item.crafting.SingleRecipeInput(in), level);
            if (found.isPresent()) {
                // SF4 ElectricFurnace registers every smelting recipe at 4 seconds;
                // as a table recipe the doubled tick count is divided by speed.
                return runTimedTotal(state, Math.max(1, 8 / speed), () -> {
                    ItemStack result = found.get().value()
                            .assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(in));
                    take(state, s -> ItemStack.isSameItemSameComponents(s, in), 1);
                    give(state, result);
                });
            }
        }
        state.putInt("progress", 0);
        return false;
    }

    private static void pan(CompoundTag state) {
        var PAN = com.slimefun.fabric.crafting.SpecialMachines.PAN_OUTPUTS;
        for (var entry : PAN.entrySet()) {
            ItemStack taken = take(state, s -> s.is(entry.getKey()), 1);
            if (!taken.isEmpty()) {
                ItemStack[] table = entry.getValue();
                give(state, table[java.util.concurrent.ThreadLocalRandom.current()
                                .nextInt(table.length)]
                        .copy());
                return;
            }
        }
    }

    private static void dustWash(CompoundTag state) {
        ItemStack sifted = take(state, s -> "SIFTED_ORE".equals(SlimefunItems.idOf(s)), 1);
        if (!sifted.isEmpty()) {
            String dust = WASHER_DUSTS[java.util.concurrent.ThreadLocalRandom.current()
                    .nextInt(WASHER_DUSTS.length)];
            give(state, SlimefunItems.get(dust) != null ? SlimefunItems.stack(dust)
                    : new ItemStack(Items.FLINT));
            return;
        }
        ItemStack pulverized = take(state, s -> "PULVERIZED_ORE".equals(SlimefunItems.idOf(s)), 1);
        if (!pulverized.isEmpty() && SlimefunItems.get("PURE_ORE_CLUSTER") != null) {
            give(state, SlimefunItems.stack("PURE_ORE_CLUSTER"));
            return;
        }
        ItemStack sand = take(state, s -> s.is(Items.SAND), 1);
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
    private static boolean enchantOp(CompoundTag state, boolean onto, int speed) {
        int count = applicableEnchants(state, onto);
        if (count <= 0) {
            state.putInt("progress", 0);
            return false;
        }
        // SF4 MachineRecipe durations are seconds and double into machine ticks:
        // enchanter 75s/enchantment, disenchanter 90s, both divided by speed.
        int need = Math.max(1, ((onto ? 75 : 90) * count / speed) * 2);
        int progress = state.getIntOr("progress", 0) + 1;
        if (progress >= need) {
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
            if (stored == null || stored.isEmpty()) {
                return 0;
            }
            int count = 0;
            for (var h : stored.keySet()) {
                // SF4 AutoEnchanter: every applicable stored enchantment counts
                // (use-enchant-level-limit / max-enchants default to disabled upstream)
                // and is applied at full book level regardless of the target's
                // existing level - the "skip lower levels" logic is commented out upstream.
                if (h.value().canEnchant(target)) {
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
        if (ench == null || ench.isEmpty()) {
            return 0;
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
                // SF4 uses addUnsafeEnchantments: the book level wins unconditionally
                // (even downgrading a higher existing level).
                if (h.value().canEnchant(target)) {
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
            // SF4 transferEnchantments: the anvil repair cost moves onto the book
            // and the disenchanted item's repair cost resets to zero.
            int repairCost = item.getOrDefault(DataComponents.REPAIR_COST, 0);
            if (repairCost > 0) {
                book.set(DataComponents.REPAIR_COST, repairCost);
            }
            stripped.remove(DataComponents.REPAIR_COST);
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
    private static boolean bookBindOp(CompoundTag state, int speed) {
        ListTag inv = state.getListOrEmpty("in");
        ItemStack a = inv.size() > 0 ? Electric.decodeStack(inv.getCompoundOrEmpty(0)) : ItemStack.EMPTY;
        ItemStack b = inv.size() > 1 ? Electric.decodeStack(inv.getCompoundOrEmpty(1)) : ItemStack.EMPTY;
        ItemEnchantments ea = a.is(Items.ENCHANTED_BOOK)
                ? a.get(DataComponents.STORED_ENCHANTMENTS) : null;
        ItemEnchantments eb = b.is(Items.ENCHANTED_BOOK)
                ? b.get(DataComponents.STORED_ENCHANTMENTS) : null;
        if (ea == null || ea.isEmpty() || eb == null || eb.isEmpty()) {
            state.putInt("progress", 0);
            return false;
        }
        // reject books holding above-vanilla-max enchantments
        for (ItemEnchantments e : List.of(ea, eb)) {
            for (var h : e.keySet()) {
                if (e.getLevel(h) > h.value().getMaxLevel()) {
                    state.putInt("progress", 0);
                    return false;
                }
            }
        }
        var merged = new java.util.LinkedHashMap<
                net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>,
                Integer>();
        ea.entrySet().forEach(en -> merged.put(en.getKey(), en.getValue()));
        // SF4 BookBinder.combineEnchantments: hasConflicts is never reset inside
        // the loop, so the first conflicting enchantment poisons the merge of ALL
        // remaining entries from the second book, not just the conflicting one.
        boolean poisoned = false;
        for (var en : eb.entrySet()) {
            var key = en.getKey();
            if (!poisoned && merged.keySet().stream().anyMatch(
                    h -> !h.equals(key) && !net.minecraft.world.item.enchantment.Enchantment
                            .areCompatible(h, key))) {
                poisoned = true;
            }
            if (poisoned) {
                continue;
            }
            merged.merge(key, en.getValue(), (l1, l2) -> {
                int max = key.value().getMaxLevel();
                return Math.min(l1.equals(l2) ? l1 + 1 : Math.max(l1, l2), max);
            });
        }
        if (merged.isEmpty()
                || merged.equals(toMap(ea)) || merged.equals(toMap(eb))) {
            state.putInt("progress", 0);
            return false;
        }
        // SF4 BookBinder: 25s per merged enchantment divided by speed, doubled
        // into machine ticks like every MachineRecipe.
        int need = Math.max(1, (25 * (merged.size() / speed)) * 2);
        int progress = state.getIntOr("progress", 0) + 1;
        if (progress < need) {
            state.putInt("progress", progress);
            return true;
        }
        state.putInt("progress", 0);
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        var mutable = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        merged.forEach(mutable::set);
        book.set(DataComponents.STORED_ENCHANTMENTS, mutable.toImmutable());
        consumeOne(inv, 0);
        consumeOne(inv, 1);
        state.put("in", inv);
        give(state, book);
        return true;
    }

    private static java.util.Map<net.minecraft.core.Holder<
            net.minecraft.world.item.enchantment.Enchantment>, Integer> toMap(ItemEnchantments e) {
        var map = new java.util.LinkedHashMap<net.minecraft.core.Holder<
                net.minecraft.world.item.enchantment.Enchantment>, Integer>();
        e.entrySet().forEach(en -> map.put(en.getKey(), en.getValue()));
        return map;
    }

    /** GEO miner: pulls from the chunk's resource supplies (first minable, registry order). */
    private static void geoMineProduce(ServerLevel level, String pos, CompoundTag state) {
        String key = state.getStringOr("mining_res", "");
        state.putString("mining_res", "");
        var res = com.slimefun.fabric.gps.GeoResources.all().get(key);
        if (res == null) {
            return;
        }
        ItemStack out = SlimefunItems.get(res.itemId()) != null
                ? SlimefunItems.stack(res.itemId())
                : new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM
                        .getValue(net.minecraft.resources.Identifier.parse(res.itemId())));
        give(state, out);
    }


    /** Charging bench: adds its energy-per-tick to every rechargeable item inside. */
    private static boolean chargeItems(CompoundTag state, Electric.MachineCfg cfg) {
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            // SF4 #4184: the bench only recharges ItemStacks of exactly 1 item.
            if (s.isEmpty() || s.getCount() != 1) {
                continue;
            }
            // SF4 ChargingBench: a zero-energy probe distinguishes Rechargeable
            // items (addItemCharge is a no-op at 0 but identifies the interface).
            ItemStack probe = s.copy();
            if (!com.slimefun.fabric.item.Gadgets.addCharge(probe, 0)) {
                // SF4: non-rechargeable Slimefun items are pushed to the output
                // slots when they fit; vanilla items are left alone, and the
                // scan continues to the next input slot either way.
                if (com.slimefun.fabric.SlimefunItems.idOf(s) != null && fitsOut(state, s)) {
                    give(state, s.copyWithCount(1));
                    write(inv, i, ItemStack.EMPTY, state, "in");
                }
                continue;
            }
            // SF4: energyConsumption / 2 is added per tick; energy is drawn only
            // when charge was actually transferred, and the scan stops at the
            // first rechargeable item whether or not it took charge.
            float before = com.slimefun.fabric.item.Gadgets.charge(s);
            ItemStack chargedCopy = s.copy();
            com.slimefun.fabric.item.Gadgets.addCharge(chargedCopy, cfg.energy() / 2F);
            if (com.slimefun.fabric.item.Gadgets.charge(chargedCopy) > before) {
                write(inv, i, chargedCopy, state, "in");
                return true;
            }
            // Full rechargeable: ejected to the output when it fits.
            if (fitsOut(state, s)) {
                give(state, s.copyWithCount(1));
                write(inv, i, ItemStack.EMPTY, state, "in");
            }
            return false;
        }
        return false;
    }

    private static boolean fitsOut(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack cur = i < out.size() ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty()
                    || (ItemStack.isSameItemSameComponents(cur, stack)
                            && cur.getCount() + stack.getCount() <= cur.getMaxStackSize())) {
                return true;
            }
        }
        return false;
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

    /**
     * SF4 CropGrowthAccelerator: scans the machine's own Y level in a square of
     * the tier radius (3 / 4 for tier 2), grows at most one crop per tick and
     * only when an organic fertilizer item is consumed from the input.
     */
    private static boolean cropAccelerate(ServerLevel level, String pos, CompoundTag machineState, String id) {
        int radius = id.endsWith("_2") ? 4 : 3;
        BlockPos center = Electric.blockPos(pos);
        for (BlockPos p : BlockPos.betweenClosed(
                center.offset(-radius, 0, -radius), center.offset(radius, 0, radius))) {
            if (!canGrowOneStage(level, p)) {
                continue;
            }
            ItemStack fert = take(machineState,
                    s -> "FERTILIZER".equals(SlimefunItems.idOf(s)), 1);
            if (fert.isEmpty()) {
                return false;
            }
            growOneStage(level, p);
            return true;
        }
        return false;
    }

    private static boolean canGrowOneStage(ServerLevel level, BlockPos p) {
        var state = level.getBlockState(p);
        if (!isAcceleratorCrop(state)) {
            return false;
        }
        var prop = agePropertyOf(state);
        if (prop == null) {
            return false;
        }
        int age = state.getValue(prop);
        int max = prop.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
        return age < max;
    }

    private static void growOneStage(ServerLevel level, BlockPos p) {
        var state = level.getBlockState(p);
        var prop = agePropertyOf(state);
        if (prop == null) {
            return;
        }
        level.setBlock(p, state.setValue(prop, state.getValue(prop) + 1), 3);
        level.levelEvent(2005, p, 0);
    }

    private static net.minecraft.world.level.block.state.properties.IntegerProperty agePropertyOf(
            net.minecraft.world.level.block.state.BlockState state) {
        for (var prop : new net.minecraft.world.level.block.state.properties.IntegerProperty[] {
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_1,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_15,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_25}) {
            if (state.hasProperty(prop)) {
                return prop;
            }
        }
        return null;
    }

    /**
     * ProduceCollector gate: an input item (BUCKET/BOWL) is present and a
     * matching adult animal (cow/goat resp. mooshroom) is within range 2.
     */
    private static boolean produceReady(ServerLevel level, String pos, CompoundTag state) {
        BlockPos p = Electric.blockPos(pos);
        AABB box = new AABB(p).inflate(2);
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
}
