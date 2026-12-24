package com.slimefun.fabric.addons;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.Addons;
import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunCommands;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.api.SlimefunAddon;
import com.slimefun.fabric.api.SlimefunAddonRegistry;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * GeneticChickengineering-Reborn mechanics, ported against the upstream source
 * in {@code upstream/geneticchickengineering}.
 *
 * <p>Machines use the port's vanilla-compatible machine inventory rather than
 * invented click-to-load storage: the sequencer learns unseen DNA in 30 s,
 * the private coop keeps two adult parents and produces a baby every 60 s,
 * excitation chambers keep their chicken and emit its typing's resource at the
 * upstream DNA-dependent rate divided by machine speed, and the restoration
 * chamber consumes seeds to heal 0.25 health per seed at the default 2 s rate.
 * Work is paid for from the surrounding EnergyNet capacitor pool each Slimefun
 * machine tick, like upstream AContainer machines.
 */
public final class GeneticChickengineering implements SlimefunAddon {

    private static final String CHICKEN_NET = "GCE_CHICKEN_NET";
    private static final String WATER_EGG = "GCE_WATER_EGG";
    private static final String LAVA_EGG = "GCE_LAVA_EGG";
    private static final String SEQUENCER = "GCE_GENETIC_SEQUENCER";
    private static final String PRIVATE_COOP = "GCE_PRIVATE_COOP";
    private static final String EXCITATION_CHAMBER = "GCE_EXCITATION_CHAMBER";
    private static final String EXCITATION_CHAMBER_2 = "GCE_EXCITATION_CHAMBER_2";
    private static final String EXCITATION_CHAMBER_3 = "GCE_EXCITATION_CHAMBER_3";
    private static final String RESTORATION_CHAMBER = "GCE_RESTORATION_CHAMBER";
    private static final String GROWTH_CHAMBER = "GCE_GROWTH_CHAMBER";

    private static final Set<String> MACHINE_IDS = Set.of(
            SEQUENCER, PRIVATE_COOP, EXCITATION_CHAMBER,
            EXCITATION_CHAMBER_2, EXCITATION_CHAMBER_3, RESTORATION_CHAMBER, GROWTH_CHAMBER);
    private static final Set<String> EXCITERS = Set.of(
            EXCITATION_CHAMBER, EXCITATION_CHAMBER_2, EXCITATION_CHAMBER_3);

    // Upstream default config.yml values. There is no per-addon config surface
    // in this port; configurable pain, resource failure, growth chamber, and
    // non-default rates are intentionally outside this slice.
    private static final int RESOURCE_BASE_TIME_SECONDS = 14;
    private static final int RESOURCE_FAIL_RATE = 0;
    private static final int HEAL_RATE_SECONDS = 2;
    private static final int MAX_NETWORK_SIZE = 200;

    private static final Map<Integer, Ingredient> PRODUCTS = new HashMap<>();
    private static final Map<String, Integer> TYPE_BY_CHICKEN_ID = new HashMap<>();

    private record Operation(String kind, int totalTicks, ItemStack output,
            Map<Integer, Integer> consume) {}

    @Override
    public void onSlimefunRegister(SlimefunAddonRegistry registry) {
        loadProducts();
        UseEntityCallback.EVENT.register(GeneticChickengineering::captureChicken);
        UseBlockCallback.EVENT.register(GeneticChickengineering::useOnBlock);
        // Upstream ResourceEgg cancels every right-click; the spawn egg base
        // would otherwise spawn its mob when used on a fluid.
        UseItemCallback.EVENT.register((player, level, hand) ->
                !level.isClientSide() && isResourceEgg(SlimefunItems.idOf(player.getItemInHand(hand)))
                        ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % Electric.TICK_INTERVAL == 0) {
                tickMachines(server);
            }
        });
    }

    /** Product table extracted from the pack's upstream-generated chicken
     *  directory recipes. The table is data-driven so the guide and machine can
     *  never disagree. */
    private static void loadProducts() {
        PRODUCTS.clear();
        TYPE_BY_CHICKEN_ID.clear();
        for (int type = 0; type < ChickenGenetics.TYPE_KEYS.length; type++) {
            TYPE_BY_CHICKEN_ID.put("GCE_" + ChickenGenetics.TYPE_KEYS[type] + "_CHICKEN", type);
        }
        for (JsonElement element : SlimefunData.recipes) {
            JsonObject recipe = element.getAsJsonObject();
            if (!recipe.has("out") || !recipe.get("out").isJsonPrimitive()
                    || !TYPE_BY_CHICKEN_ID.containsKey(recipe.get("out").getAsString())) {
                continue;
            }
            var grid = recipe.getAsJsonArray("grid");
            if (grid.size() <= 5 || !grid.get(4).isJsonObject() || !grid.get(5).isJsonObject()) {
                continue;
            }
            JsonObject chicken = grid.get(4).getAsJsonObject();
            if (!chicken.has("sf") || !PocketChickens.ITEM_ID.equals(chicken.get("sf").getAsString())) {
                continue;
            }
            Ingredient product = Ingredient.parse(grid.get(5).getAsJsonObject());
            if (product != null) {
                PRODUCTS.put(TYPE_BY_CHICKEN_ID.get(recipe.get("out").getAsString()), product);
            }
        }
    }

    /** Upstream ChickenNet: drop one Pocket Chicken at the chicken, play the
     *  egg sound, and remove exactly the captured entity. The net is not consumed. */
    private static InteractionResult captureChicken(
            Player player, Level level, InteractionHand hand,
            net.minecraft.world.entity.Entity entity, EntityHitResult hit) {
        if (level.isClientSide() || !(entity instanceof Chicken chicken)
                || !CHICKEN_NET.equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
            return InteractionResult.PASS;
        }
        if (!Addons.isEnabled("geneticchickengineering")
                || SlimefunItems.disabledFor(level.getServer(), CHICKEN_NET)
                || !Researches.isUnlocked(player, CHICKEN_NET)) {
            return InteractionResult.FAIL;
        }
        if (!(player instanceof ServerPlayer)) {
            return InteractionResult.PASS;
        }

        ItemStack captured = PocketChickens.capture(chicken);
        if (level instanceof ServerLevel serverLevel) {
            ItemEntity drop = new ItemEntity(serverLevel,
                    chicken.getX(), chicken.getY() + chicken.getBbHeight() / 2.0, chicken.getZ(), captured);
            drop.setDefaultPickUpDelay();
            serverLevel.addFreshEntity(drop);
            serverLevel.playSound(null, chicken.blockPosition(), SoundEvents.CHICKEN_EGG,
                    SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        chicken.discard();
        return InteractionResult.SUCCESS;
    }

    /** Pocket Chickens release on the clicked face like upstream. Machine
     *  insertion is intentionally not a click shortcut: empty-handed machine
     *  use falls through to the standard electric machine GUI. */
    private static InteractionResult useOnBlock(
            Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)
                || !(player instanceof ServerPlayer)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        String heldId = SlimefunItems.idOf(held);
        if (CHICKEN_NET.equals(heldId)) {
            // Upstream ChickenNet cancels ordinary right-clicks so the COBWEB
            // base is never placed as a vanilla block.
            return Addons.isEnabled("geneticchickengineering")
                    ? InteractionResult.FAIL : InteractionResult.FAIL;
        }
        if (!isResourceEgg(heldId) && !PocketChickens.ITEM_ID.equals(heldId)) {
            return InteractionResult.PASS;
        }
        if (!Addons.isEnabled("geneticchickengineering")
                || SlimefunItems.disabledFor(level.getServer(), heldId)
                || !Researches.isUnlocked(player, heldId)) {
            return InteractionResult.FAIL;
        }

        BlockPos spawnPos = hit.getBlockPos().relative(hit.getDirection());
        if (isResourceEgg(heldId)) {
            return useResourceEgg((ServerPlayer) player, serverLevel, spawnPos, hit, held,
                    WATER_EGG.equals(heldId));
        }
        Chicken chicken = PocketChickens.spawn(serverLevel, held, spawnPos);
        if (chicken == null || !serverLevel.addFreshEntity(chicken)) {
            return InteractionResult.FAIL;
        }
        if (!player.isCreative()) {
            held.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean isResourceEgg(String id) {
        return WATER_EGG.equals(id) || LAVA_EGG.equals(id);
    }

    /** Upstream ResourceEgg: place the fluid against the clicked face, or let
     *  water evaporate in the Nether (default allow-nether-water: false). */
    private static InteractionResult useResourceEgg(ServerPlayer player, ServerLevel level,
            BlockPos pos, BlockHitResult hit, ItemStack held, boolean water) {
        if (level.isOutsideBuildHeight(pos) || !level.mayInteract(player, pos)
                || !player.mayUseItemAt(pos, hit.getDirection(), held)
                || !level.getBlockState(pos).canBeReplaced()) {
            return InteractionResult.FAIL;
        }
        if (water && level.dimension() == Level.NETHER) {
            level.sendParticles(ParticleTypes.CLOUD,
                    pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 5, 0.0, 0.0, 0.0, 0.0);
            level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
        } else {
            level.setBlockAndUpdate(pos, (water ? Blocks.WATER : Blocks.LAVA).defaultBlockState());
        }
        if (!player.isCreative()) {
            held.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    /** Public for behavioral GameTests; normally invoked every 0.5 seconds by
     *  the server tick callback registered above. */
    public static void tickMachines(MinecraftServer server) {
        if (!Addons.isEnabled("geneticchickengineering")) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        java.util.List<Map.Entry<String, String>> machineBlocks = new java.util.ArrayList<>();
        for (String mid : MACHINE_IDS) {
            for (String key : storage.keysWithId(mid)) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
                machineBlocks.add(Map.entry(key, mid));
            }
        }
        for (Map.Entry<String, String> entry : machineBlocks) {
            String id = entry.getValue();
            if (SlimefunItems.disabledFor(server, id)
                    || SlimefunCommands.tickSkipped(entry.getKey())) {
                continue;
            }
            ServerLevel level = levelFor(server, entry.getKey());
            if (level == null) {
                continue;
            }
            BlockPos pos = Electric.blockPos(entry.getKey());
            if (!level.hasChunkAt(pos) || !id.equals(SlimefunBlocks.idAt(level, pos))) {
                continue;
            }
            CompoundTag state = storage.machineState(entry.getKey());
            Electric.MachineCfg cfg = Electric.machine(id);
            if (cfg != null && tickMachine(storage, blocks, entry.getKey(), level, pos, id, cfg, state)) {
                storage.touchMachines();
            }
        }
    }

    private static boolean tickMachine(SlimefunStorage storage, Map<String, String> blocks,
            String key, ServerLevel level, BlockPos pos, String id,
            Electric.MachineCfg cfg, CompoundTag state) {
        String active = state.getStringOr("gce_op", "");
        if (active.isEmpty()) {
            Operation next = findOperation(id, state, cfg);
            if (next == null || next.output().isEmpty() || !fitsOutput(state, next.output())) {
                state.putBoolean("powered", false);
                return false;
            }
            for (Map.Entry<Integer, Integer> consumption : next.consume().entrySet()) {
                consumeInput(state, consumption.getKey(), consumption.getValue());
            }
            state.putString("gce_op", next.kind());
            state.put("gce_output", Electric.encodeStack(next.output()));
            state.putInt("progress", 0);
            state.putInt("progress_max", next.totalTicks());
            return true;
        }

        if ("coop".equals(active) && level.getRandom().nextDouble() < 0.25) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART,
                    pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    2, 0.2, 0.0, 0.2, 0.0);
        }
        if (!activeInputValid(active, state)) {
            clearOperation(state);
            state.putBoolean("powered", false);
            return true;
        }
        if (!drain(storage, blocks, key, cfg.energy())) {
            state.putBoolean("powered", false);
            return true;
        }
        state.putBoolean("powered", true);

        int total = state.getIntOr("progress_max", 0);
        int progress = state.getIntOr("progress", 0);
        if (progress < total) {
            // AContainer's CraftingOperation adds one per machine tick. The
            // excitation speed tier was already applied to the recipe length.
            state.putInt("progress", progress + 1);
            return true;
        }

        ItemStack output = Electric.decodeStack(state.getCompound("gce_output").orElse(new CompoundTag()));
        if (!output.isEmpty()) {
            pushOutput(state, output);
        }
        clearOperation(state);
        return true;
    }

    private static Operation findOperation(String id, CompoundTag state, Electric.MachineCfg cfg) {
        if (SEQUENCER.equals(id)) {
            return findSequencerOperation(state);
        }
        if (PRIVATE_COOP.equals(id)) {
            return findCoopOperation(state);
        }
        if (EXCITERS.contains(id)) {
            return findExcitationOperation(state, cfg);
        }
        if (RESTORATION_CHAMBER.equals(id)) {
            return findRestorationOperation(state);
        }
        if (GROWTH_CHAMBER.equals(id)) {
            return findGrowthOperation(state);
        }
        return null;
    }

    /** Upstream GeneticSequencer: one unlearned Pocket Chicken, 30 seconds,
     *  input consumed at operation start, learned copy as output. */
    private static Operation findSequencerOperation(CompoundTag state) {
        for (int slot = 0; slot < 2; slot++) {
            ItemStack input = input(state, slot);
            if (!PocketChickens.isPocketChicken(input) || PocketChickens.isLearned(input)) {
                continue;
            }
            ItemStack output = PocketChickens.learn(input);
            if (!output.isEmpty()) {
                return new Operation("sequencer", 30 * 2, output, Map.of(slot, 1));
            }
        }
        return null;
    }

    /** Upstream PrivateCoop: both input slots must contain adult Pocket
     *  Chickens; parents stay in the machine and a freshly generated baby is
     *  produced every 60 seconds. */
    private static Operation findCoopOperation(CompoundTag state) {
        ItemStack first = input(state, 0);
        ItemStack second = input(state, 1);
        if (!PocketChickens.isAdult(first) || !PocketChickens.isAdult(second)) {
            return null;
        }
        ItemStack baby = PocketChickens.breed(first, second);
        return baby.isEmpty() ? null
                : new Operation("coop", 60 * 2, baby, Map.of());
    }

    /** Upstream ExcitationChamber: an adult chicken remains inserted and its
     *  resource is produced after (base + tier - 2*strength) / machine speed
     *  seconds. DNA strength is the number of homozygous dominant pairs. */
    private static Operation findExcitationOperation(CompoundTag state, Electric.MachineCfg cfg) {
        for (int slot = 0; slot < 2; slot++) {
            ItemStack chicken = input(state, slot);
            if (!PocketChickens.isAdult(chicken)) {
                continue;
            }
            String dna = PocketChickens.dnaOf(chicken);
            Ingredient product = PRODUCTS.get(ChickenGenetics.typing(dna));
            if (product == null) {
                continue;
            }
            ItemStack output;
            if (RESOURCE_FAIL_RATE > 0
                    && levelRandom().nextInt(100) < RESOURCE_FAIL_RATE) {
                output = new ItemStack(Items.EGG);
            } else {
                output = product.stack();
            }
            if (output.isEmpty() || output.getItem() == Items.BARRIER) {
                continue;
            }
            int seconds = (RESOURCE_BASE_TIME_SECONDS + ChickenGenetics.tier(dna)
                    - 2 * ChickenGenetics.strength(dna)) / Math.max(1, cfg.speed());
            return new Operation("excitation", Math.max(0, seconds) * 2, output, Map.of());
        }
        return null;
    }

    /** Upstream GrowthChamber: a baby Pocket Chicken plus a FULL stack of seeds
     *  (both consumed at start) grows the chicken to an adult in growth-chamber-time
     *  seconds (upstream default 60). */
    private static Operation findGrowthOperation(CompoundTag state) {
        int chickenSlot = -1;
        int seedSlot = -1;
        ItemStack chicken = ItemStack.EMPTY;
        ItemStack seed = ItemStack.EMPTY;
        for (int slot = 0; slot < 2; slot++) {
            ItemStack input = input(state, slot);
            if (PocketChickens.isPocketChicken(input) && !PocketChickens.isAdult(input) && chickenSlot < 0) {
                chickenSlot = slot;
                chicken = input;
            } else if (isChickenFood(input) && seedSlot < 0) {
                seedSlot = slot;
                seed = input;
            }
        }
        if (chickenSlot < 0 || seedSlot < 0) {
            return null;
        }
        if (seed.getCount() < seed.getMaxStackSize()) {
            return null;
        }
        ItemStack output = PocketChickens.grown(chicken);
        if (output.isEmpty()) {
            return null;
        }
        return new Operation("growth", 60 * 2, output,
                Map.of(chickenSlot, 1, seedSlot, seed.getMaxStackSize()));
    }

    /** Upstream RestorationChamber: one seed heals 0.25 health, consuming only
     *  the number of seeds needed to reach 4.0; duration is heal-rate per seed. */
    private static Operation findRestorationOperation(CompoundTag state) {
        int chickenSlot = -1;
        int seedSlot = -1;
        ItemStack chicken = ItemStack.EMPTY;
        ItemStack seed = ItemStack.EMPTY;
        for (int slot = 0; slot < 2; slot++) {
            ItemStack input = input(state, slot);
            if (PocketChickens.isPocketChicken(input) && chickenSlot < 0) {
                chickenSlot = slot;
                chicken = input;
            } else if (isChickenFood(input) && seedSlot < 0) {
                seedSlot = slot;
                seed = input;
            }
        }
        if (chickenSlot < 0 || seedSlot < 0) {
            return null;
        }

        double health = PocketChickens.health(chicken);
        int available = seed.getCount();
        int consume = 0;
        while (available > 0 && health < 4.0) {
            available--;
            consume++;
            health += 0.25;
        }
        if (consume == 0) {
            return null;
        }
        ItemStack output = PocketChickens.withHealth(chicken, health);
        if (output.isEmpty()) {
            return null;
        }
        Map<Integer, Integer> inputs = new HashMap<>();
        inputs.put(chickenSlot, 1);
        inputs.put(seedSlot, consume);
        return new Operation("restoration", HEAL_RATE_SECONDS * consume * 2,
                output, inputs);
    }

    /** While a non-consuming operation is active, upstream aborts it when the
     *  required parent/production chicken is no longer present. */
    private static boolean activeInputValid(String active, CompoundTag state) {
        return switch (active) {
            case "coop" -> PocketChickens.isAdult(input(state, 0))
                    && PocketChickens.isAdult(input(state, 1));
            case "excitation" -> PocketChickens.isAdult(input(state, 0))
                    || PocketChickens.isAdult(input(state, 1));
            default -> true;
        };
    }

    private static void clearOperation(CompoundTag state) {
        state.remove("gce_op");
        state.remove("gce_output");
        state.putInt("progress", 0);
        state.putInt("progress_max", 0);
    }

    private static boolean isChickenFood(ItemStack stack) {
        if (stack.isEmpty() || SlimefunItems.idOf(stack) != null) {
            return false;
        }
        return stack.is(Items.WHEAT_SEEDS) || stack.is(Items.BEETROOT_SEEDS)
                || stack.is(Items.MELON_SEEDS) || stack.is(Items.PUMPKIN_SEEDS)
                || stack.is(Items.TORCHFLOWER_SEEDS) || stack.is(Items.PITCHER_POD);
    }

    // ---------------- machine inventory ----------------

    private static ItemStack input(CompoundTag state, int slot) {
        ListTag inv = state.getListOrEmpty("in");
        return slot < inv.size() ? Electric.decodeStack(inv.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
    }

    private static void consumeInput(CompoundTag state, int slot, int count) {
        ListTag inv = state.getListOrEmpty("in");
        if (slot >= inv.size()) {
            return;
        }
        ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(slot));
        stack.shrink(count);
        writeSlot(inv, slot, stack);
        state.put("in", inv);
    }

    private static boolean fitsOutput(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack current = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (current.isEmpty()) {
                return true;
            }
            if (ItemStack.isSameItemSameComponents(current, stack)
                    && current.getCount() + stack.getCount() <= current.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    private static void pushOutput(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack current = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (!current.isEmpty() && ItemStack.isSameItemSameComponents(current, stack)
                    && current.getCount() + stack.getCount() <= current.getMaxStackSize()) {
                current.grow(stack.getCount());
                writeSlot(out, i, current);
                state.put("out", out);
                return;
            }
        }
        for (int i = 0; i < 6; i++) {
            ItemStack current = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (current.isEmpty()) {
                writeSlot(out, i, stack.copy());
                state.put("out", out);
                return;
            }
        }
    }

    private static void writeSlot(ListTag inv, int slot, ItemStack stack) {
        while (inv.size() <= slot) {
            inv.add(new CompoundTag());
        }
        inv.set(slot, Electric.encodeStack(stack));
    }

    // ---------------- EnergyNet pool access ----------------

    /** Same bounded six-directional capacitor-pool drain used by the other
     *  addon-owned machine runtimes (upstream AContainer consume-per-tick). */
    private static boolean drain(SlimefunStorage storage, Map<String, String> blocks,
            String pos, int amount) {
        if (amount <= 0) {
            return true;
        }
        List<String> capacitors = networkCapacitors(blocks, pos);
        int available = 0;
        for (String cap : capacitors) {
            available += storage.charge(cap);
            if (available >= amount) {
                break;
            }
        }
        if (available < amount) {
            return false;
        }
        int remaining = amount;
        for (String cap : capacitors) {
            int charge = storage.charge(cap);
            int used = Math.min(charge, remaining);
            if (used > 0) {
                storage.setCharge(cap, charge - used);
                remaining -= used;
            }
            if (remaining == 0) {
                break;
            }
        }
        return true;
    }

    private static List<String> networkCapacitors(Map<String, String> blocks, String start) {
        Set<String> electrical = new HashSet<>();
        for (Map.Entry<String, String> entry : blocks.entrySet()) {
            if (Electric.isElectric(entry.getValue())) {
                electrical.add(entry.getKey());
            }
        }
        Set<String> capacitorIds = SlimefunData.electric.getAsJsonObject("capacitors").keySet();
        Set<String> seen = new HashSet<>();
        List<String> result = new ArrayList<>();
        Deque<String> queue = new ArrayDeque<>(List.of(start));
        seen.add(start);
        boolean hasRegulator = false;
        while (!queue.isEmpty() && seen.size() <= MAX_NETWORK_SIZE) {
            String current = queue.removeFirst();
            String id = blocks.get(current);
            if ("ENERGY_REGULATOR".equals(id)) {
                hasRegulator = true;
            }
            if (capacitorIds.contains(id)) {
                result.add(current);
            }
            for (String neighbor : neighbors(current)) {
                if (electrical.contains(neighbor) && seen.add(neighbor)) {
                    queue.addLast(neighbor);
                }
            }
        }
        return hasRegulator && seen.size() <= MAX_NETWORK_SIZE ? result : List.of();
    }

    private static String[] neighbors(String key) {
        int split = key.indexOf(';');
        String dim = key.substring(0, split);
        String[] p = key.substring(split + 1).split(";");
        int x = Integer.parseInt(p[0]);
        int y = Integer.parseInt(p[1]);
        int z = Integer.parseInt(p[2]);
        String[] out = new String[6];
        int[][] directions = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int i = 0; i < 6; i++) {
            out[i] = Electric.posKey(dim, new BlockPos(
                    x + directions[i][0], y + directions[i][1], z + directions[i][2]));
        }
        return out;
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.substring(0, key.indexOf(';'));
        ResourceKey<Level> resourceKey = ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION, Identifier.parse(dim));
        return server.getLevel(resourceKey);
    }

    // RESOURCE_FAIL_RATE is an upstream config constant in this slice. This
    // indirection keeps the exact upstream expression obvious without adding a
    // static mutable random source.
    private static java.util.concurrent.ThreadLocalRandom levelRandom() {
        return java.util.concurrent.ThreadLocalRandom.current();
    }

    // ---------------- test/introspection helpers ----------------

    /** Number of typing entries resolved from the pack data (64 upstream). */
    public static int productTableSize() {
        return PRODUCTS.size();
    }

    /** Fresh product stack for a typing, used by tests to verify the data table. */
    public static ItemStack productForTyping(int typing) {
        Ingredient ingredient = PRODUCTS.get(typing);
        return ingredient == null ? ItemStack.EMPTY : ingredient.stack();
    }

    /** Exposes the upstream deterministic typing DNA for focused GameTests. */
    public static ItemStack testChickenForTyping(int typing, boolean learned, boolean baby) {
        String state = ChickenGenetics.stateForTyping(typing);
        if (!learned) {
            state = state.substring(0, 6) + '0';
        }
        return PocketChickens.fromDna(state, baby);
    }
}
