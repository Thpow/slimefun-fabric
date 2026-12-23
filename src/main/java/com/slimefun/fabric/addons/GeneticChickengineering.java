package com.slimefun.fabric.addons;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.Addons;
import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.api.SlimefunAddon;
import com.slimefun.fabric.api.SlimefunAddonRegistry;
import com.slimefun.fabric.crafting.Ingredient;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.block.Block;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Isolated implementation of the GeneticChickengineering gameplay supported
 * by the imported pack. Chickens remain vanilla-visible PLAYER_HEAD items;
 * DNA, age, and machine contents are stored in vanilla custom_data / saved data.
 *
 * <p>Machine inputs and outputs are operated by right-clicking the placed
 * Slimefun machine directly. This keeps the port independent of the unrelated
 * generic machine GUI implementation.
 */
public final class GeneticChickengineering implements SlimefunAddon {

    private static final String POCKET_CHICKEN = "GCE_POCKET_CHICKEN";
    private static final String CHICKEN_NET = "GCE_CHICKEN_NET";
    private static final String WATER_EGG = "GCE_WATER_EGG";
    private static final String LAVA_EGG = "GCE_LAVA_EGG";
    private static final String SEQUENCER = "GCE_GENETIC_SEQUENCER";
    private static final String PRIVATE_COOP = "GCE_PRIVATE_COOP";
    private static final String EXCITATION_CHAMBER = "GCE_EXCITATION_CHAMBER";
    private static final String EXCITATION_CHAMBER_2 = "GCE_EXCITATION_CHAMBER_2";
    private static final String EXCITATION_CHAMBER_3 = "GCE_EXCITATION_CHAMBER_3";
    private static final String DNA_KEY = "gce_dna";
    private static final String LEARNED_KEY = "gce_learned";
    private static final String BABY_KEY = "gce_baby";
    private static final String ENTITY_NAME_PREFIX = "sf_gce:";
    private static final String ENTITY_DATA_KEY = "gce_entity";
    private static final String ENTITY_ITEM_SUFFIX = "_item";
    private static final String DNA_TAG_PREFIX = "sf_gce_dna:";
    private static final String LEARNED_TAG = "sf_gce_learned";
    private static final String[] LOCI = {"b", "c", "d", "f", "s", "w"};

    /** ChickenTypes typing index -> ChickenTypes product key from upstream. */
    private static final String[] TYPE_KEYS = {
        "NETHERITE", "DIAMOND", "END_STONE", "BLACKSTONE", "PRISMARINE_CRYSTALS",
        "SOUL_SOIL", "SHROOMLIGHT", "GOLD", "PRISMARINE_SHARD", "BLAZE_ROD",
        "QUARTZ", "NETHERRACK", "SOUL_SAND", "GLASS", "LAPIS", "COAL",
        "EXPERIENCE", "GHAST_TEAR", "BASALT", "IRON", "ENDER_PEARL", "IRON_DUST",
        "GOLD_DUST", "STRING", "PHANTOM_MEMBRANE", "SILVER_DUST", "ZINC_DUST",
        "LEATHER", "CAKE", "SUGAR", "SPONGE", "BONE", "EMERALD", "SULFATE",
        "CRYING_OBSIDIAN", "OBSIDIAN", "NETHER_WART", "COPPER_DUST",
        "MAGNESIUM_DUST", "DIORITE", "MAGMA_CREAM", "LAVA", "TIN_DUST",
        "ANDESITE", "SNOWBALL", "GRAVEL", "ICE", "COBBLESTONE", "GLOWSTONE_DUST",
        "REDSTONE", "CACTUS", "GRANITE", "ALUMINUM_DUST", "CLAY", "OAK_LOG",
        "DIRT", "LEAD_DUST", "GUNPOWDER", "KELP", "FLINT", "SLIME_BALL", "SAND",
        "WATER", "FEATHER"
    };

    private static final Map<Integer, Ingredient> PRODUCTS = new HashMap<>();
    private static final Map<String, Integer> TYPE_BY_CHICKEN_ID = new HashMap<>();

    @Override
    public void onSlimefunRegister(SlimefunAddonRegistry registry) {
        loadProducts();
        UseEntityCallback.EVENT.register(GeneticChickengineering::captureChicken);
        UseBlockCallback.EVENT.register(GeneticChickengineering::useOnBlock);
        ServerTickEvents.END_SERVER_TICK.register(GeneticChickengineering::tickMachines);
    }

    private static void loadProducts() {
        PRODUCTS.clear();
        TYPE_BY_CHICKEN_ID.clear();
        for (int type = 0; type < TYPE_KEYS.length; type++) {
            TYPE_BY_CHICKEN_ID.put("GCE_" + TYPE_KEYS[type] + "_CHICKEN", type);
        }

        // The imported INTERACT recipes are the source of truth for the
        // product stack associated with each resource chicken.
        for (JsonElement element : SlimefunData.recipes) {
            JsonObject recipe = element.getAsJsonObject();
            if (!recipe.has("out") || !recipe.get("out").isJsonPrimitive()
                    || !TYPE_BY_CHICKEN_ID.containsKey(recipe.get("out").getAsString())) {
                continue;
            }
            var grid = recipe.getAsJsonArray("grid");
            if (grid.size() <= 5 || !grid.get(3).isJsonObject()
                    || !grid.get(4).isJsonObject() || !grid.get(5).isJsonObject()) {
                continue;
            }
            JsonObject machine = grid.get(3).getAsJsonObject();
            JsonObject chicken = grid.get(4).getAsJsonObject();
            if (!machine.has("sf") || !EXCITATION_CHAMBER.equals(machine.get("sf").getAsString())
                    || !chicken.has("sf") || !POCKET_CHICKEN.equals(chicken.get("sf").getAsString())) {
                continue;
            }
            Ingredient product = Ingredient.parse(grid.get(5).getAsJsonObject());
            if (product != null) {
                PRODUCTS.put(TYPE_BY_CHICKEN_ID.get(recipe.get("out").getAsString()), product);
            }
        }
    }

    private static InteractionResult captureChicken(
            Player player, Level level, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.entity.Entity entity, EntityHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.PASS;
        }
        if (!CHICKEN_NET.equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
            return InteractionResult.PASS;
        }
        if (!Addons.isEnabled("geneticchickengineering")) {
            return InteractionResult.FAIL;
        }
        if (!(player instanceof ServerPlayer serverPlayer) || !(entity instanceof Chicken chicken)) {
            return InteractionResult.PASS;
        }
        if (!Researches.isUnlocked(player, CHICKEN_NET)) {
            return InteractionResult.FAIL;
        }

        String entityMarker = chicken.getCustomName() == null
                ? "" : chicken.getCustomName().getString();
        String dna = entityDna(chicken);
        boolean learned = chicken.entityTags().contains(LEARNED_TAG)
                || entityMarker.startsWith(ENTITY_NAME_PREFIX) && entityMarker.endsWith(":learned");
        if (learned && chicken.isCustomNameVisible()) {
            String display = "(" + typeDisplayName(typing(dna)) + ")";
            String name = chicken.getCustomName() == null
                    ? "" : chicken.getCustomName().getString().replace(display, "");
            if (name.isEmpty()) {
                chicken.setCustomName(null);
                chicken.setCustomNameVisible(false);
            } else {
                chicken.setCustomName(Component.literal(name));
            }
        }
        ItemStack pocketChicken = SlimefunItems.stack(POCKET_CHICKEN);
        setChickenData(pocketChicken, dna, learned, chicken.isBaby());

        // Upstream's AnimalsAdapter preserves the chicken's gameplay metadata
        // (health, custom name, age, effects, attributes, flags) in the item.
        TagValueOutput output = TagValueOutput.createWithContext(
                ProblemReporter.DISCARDING, chicken.registryAccess());
        chicken.saveWithoutId(output);
        CompoundTag entityData = output.buildResult();
        entityData.putString("id", "minecraft:chicken");
        CompoundTag itemData = stackData(pocketChicken);
        itemData.put(ENTITY_DATA_KEY, entityData);
        pocketChicken.set(DataComponents.CUSTOM_DATA, CustomData.of(itemData));
        refreshPocketLore(pocketChicken);

        BlockPos dropPos = chicken.blockPosition();
        chicken.discard();
        Block.popResource(level, dropPos, pocketChicken);
        ((ServerLevel) level).playSound(null, dropPos, net.minecraft.sounds.SoundEvents.CHICKEN_EGG,
                net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult useOnBlock(
            Player player, Level level, net.minecraft.world.InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)
                || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        BlockPos pos = hit.getBlockPos();
        String machineId = SlimefunBlocks.idAt(level, pos);
        ItemStack heldStack = player.getItemInHand(hand);
        String heldId = SlimefunItems.idOf(heldStack);
        boolean pocketChicken = POCKET_CHICKEN.equals(heldId);
        boolean resourceEgg = WATER_EGG.equals(heldId) || LAVA_EGG.equals(heldId);
        boolean gceMachine = SEQUENCER.equals(machineId) || PRIVATE_COOP.equals(machineId)
                || isExcitationChamber(machineId);
        if (!Addons.isEnabled("geneticchickengineering")
                && (pocketChicken || resourceEgg || gceMachine || CHICKEN_NET.equals(heldId))) {
            return InteractionResult.FAIL;
        }
        if (CHICKEN_NET.equals(heldId)) {
            return InteractionResult.FAIL;
        }
        if (resourceEgg) {
            return useResourceEgg(serverPlayer, serverLevel, hit, hand, WATER_EGG.equals(heldId));
        }
        if (pocketChicken && !gceMachine) {
            return releaseChicken(serverPlayer, serverLevel, hit, hand);
        }
        if (!SEQUENCER.equals(machineId) && !PRIVATE_COOP.equals(machineId)
                && !isExcitationChamber(machineId)) {
            return InteractionResult.PASS;
        }

        String stateKey = level.dimension().identifier() + ";" + pos.getX() + ";"
                + pos.getY() + ";" + pos.getZ();
        SlimefunStorage storage = SlimefunStorage.get(serverLevel.getServer());
        CompoundTag state = storage.machineState(stateKey);
        ItemStack held = player.getItemInHand(hand);

        if (player.isShiftKeyDown() && held.isEmpty()) {
            ejectMachineContents(serverPlayer, state, storage);
            return InteractionResult.SUCCESS;
        }
        if (!POCKET_CHICKEN.equals(SlimefunItems.idOf(held))) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Use a Pocket Chicken here, or sneak-right-click with an empty hand to retrieve it."));
            return InteractionResult.SUCCESS;
        }

        String dna = getOrCreateDna(held);
        boolean baby = chickenIsBaby(held);
        boolean learned = isLearned(held);
        if (SEQUENCER.equals(machineId)) {
            if (learned) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "This chicken's DNA has already been sequenced."));
                return InteractionResult.SUCCESS;
            }
            if (state.contains("gce_dna")) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "The Genetic Sequencer is already processing a chicken."));
                return InteractionResult.SUCCESS;
            }
            storeChicken(state, "gce_dna", dna, "gce_learned", learned, "gce_baby", baby, held);
            state.putLong("gce_due", level.getGameTime() + 600);
            state.putString("gce_kind", "sequencer");
        } else if (PRIVATE_COOP.equals(machineId)) {
            if (baby) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "The Private Coop requires adult Pocket Chickens."));
                return InteractionResult.SUCCESS;
            }
            String parentKey = !state.contains("gce_parent_a")
                    ? "gce_parent_a" : !state.contains("gce_parent_b") ? "gce_parent_b" : null;
            if (parentKey == null) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "The Private Coop already has two parent chickens."));
                return InteractionResult.SUCCESS;
            }
            storeChicken(state, parentKey, dna,
                    parentKey + "_learned", learned, parentKey + "_baby", false, held);
            state.putString("gce_kind", "coop");
            if (state.contains("gce_parent_a") && state.contains("gce_parent_b")) {
                state.putLong("gce_due", level.getGameTime() + 1200);
                state.putString("gce_kind", "coop");
            }
        } else {
            if (baby) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "The Excitation Chamber only processes adult Pocket Chickens."));
                return InteractionResult.SUCCESS;
            }
            if (state.contains("gce_dna")) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "The Excitation Chamber already contains a chicken."));
                return InteractionResult.SUCCESS;
            }
            storeChicken(state, "gce_dna", dna, "gce_learned", learned, "gce_baby", false, held);
            state.putLong("gce_due", level.getGameTime() + productionTicks(dna, machineSpeed(machineId)));
            state.putString("gce_kind", "excitation");
        }

        held.shrink(1);
        storage.touchMachines();
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult useResourceEgg(
            ServerPlayer player, ServerLevel level, BlockHitResult hit,
            net.minecraft.world.InteractionHand hand, boolean water) {
        String itemId = water ? WATER_EGG : LAVA_EGG;
        if (!Researches.isUnlocked(player, itemId)) {
            return InteractionResult.FAIL;
        }
        BlockPos placePos = hit.getBlockPos().relative(hit.getDirection());
        if (!level.getBlockState(placePos).canBeReplaced()) {
            return InteractionResult.SUCCESS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (water && level.dimension() == Level.NETHER) {
            // Upstream default allow-nether-water=false: the egg evaporates
            // with a cloud puff and lava-extinguish sound in the Nether.
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                    placePos.getX() + 0.5, placePos.getY(), placePos.getZ() + 0.5,
                    5, 0.0, 0.0, 0.0, 0.0);
            level.playSound(null, placePos, net.minecraft.sounds.SoundEvents.LAVA_EXTINGUISH,
                    net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
        } else {
            level.setBlockAndUpdate(placePos, water
                    ? net.minecraft.world.level.block.Blocks.WATER.defaultBlockState()
                    : net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState());
        }
        if (!player.isCreative()) {
            held.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult releaseChicken(
            ServerPlayer player, ServerLevel level, BlockHitResult hit,
            net.minecraft.world.InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        var chickenType = com.slimefun.fabric.EntityLookup.byId("chicken");
        var entity = chickenType == null ? null
                : chickenType.create(level, EntitySpawnReason.NATURAL);
        if (!(entity instanceof Chicken chicken)) {
            return InteractionResult.FAIL;
        }
        CompoundTag entityData = stackData(held).getCompound(ENTITY_DATA_KEY).orElse(null);
        if (entityData != null) {
            chicken.load(TagValueInput.create(
                    ProblemReporter.DISCARDING, chicken.registryAccess(), entityData));
        } else {
            chicken.setBaby(chickenIsBaby(held));
        }
        BlockPos spawnPos = hit.getBlockPos().relative(hit.getDirection());
        chicken.snapTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5,
                chicken.getYRot(), chicken.getXRot());
        String dna = getOrCreateDna(held);
        for (String tag : java.util.Set.copyOf(chicken.entityTags())) {
            if (tag.startsWith(DNA_TAG_PREFIX) || tag.equals(LEARNED_TAG)
                    || tag.startsWith(ENTITY_NAME_PREFIX)) {
                chicken.removeTag(tag);
            }
        }
        chicken.addTag(DNA_TAG_PREFIX + dna);
        boolean learned = isLearned(held);
        if (learned) {
            chicken.addTag(LEARNED_TAG);
            String typeName = "(" + typeDisplayName(typing(dna)) + ")";
            Component customName = chicken.getCustomName();
            String name = customName == null ? typeName
                    : customName.getString() + " " + typeName;
            chicken.setCustomName(Component.literal(name).withStyle(ChatFormatting.WHITE));
            chicken.setCustomNameVisible(true);
        }
        if (!level.addFreshEntity(chicken)) {
            return InteractionResult.FAIL;
        }
        if (!player.isCreative()) {
            held.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    private static void ejectMachineContents(
            ServerPlayer player, CompoundTag state, SlimefunStorage storage) {
        String kind = state.getStringOr("gce_kind", "");
        if ("coop".equals(kind)) {
            ejectChicken(player, state, "gce_parent_a", "gce_parent_a_learned",
                    "gce_parent_a_baby");
            ejectChicken(player, state, "gce_parent_b", "gce_parent_b_learned",
                    "gce_parent_b_baby");
        } else if ("sequencer".equals(kind) || "excitation".equals(kind)) {
            ejectChicken(player, state, "gce_dna", "gce_learned", "gce_baby");
        }
        clearMachineState(state);
        storage.touchMachines();
    }

    private static void ejectChicken(
            ServerPlayer player, CompoundTag state, String dnaKey, String learnedKey,
            String babyKey) {
        if (!state.contains(dnaKey)) {
            return;
        }
        ItemStack chicken = storedChicken(state, dnaKey);
        setChickenData(chicken, state.getStringOr(dnaKey, randomDna()),
                state.getBooleanOr(learnedKey, false), state.getBooleanOr(babyKey, false));
        giveOrDrop(player, chicken);
    }

    public static void tickMachines(MinecraftServer server) {
        if (!Addons.isEnabled("geneticchickengineering")) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        for (Map.Entry<String, String> entry : storage.blockMap().entrySet()) {
            String id = entry.getValue();
            if (!SEQUENCER.equals(id) && !PRIVATE_COOP.equals(id)
                    && !isExcitationChamber(id)) {
                continue;
            }
            String[] parts = entry.getKey().split(";", -1);
            if (parts.length != 4) {
                continue;
            }
            ServerLevel level = null;
            for (ServerLevel candidate : server.getAllLevels()) {
                if (candidate.dimension().identifier().toString().equals(parts[0])) {
                    level = candidate;
                    break;
                }
            }
            if (level == null) {
                continue;
            }
            BlockPos pos;
            try {
                pos = new BlockPos(Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (!level.hasChunkAt(pos) || !id.equals(SlimefunBlocks.idAt(level, pos))) {
                continue;
            }
            CompoundTag state = storage.machineState(entry.getKey());
            if (!state.contains("gce_due") || level.getGameTime() < state.getLongOr("gce_due", 0)) {
                continue;
            }

            String kind = state.getStringOr("gce_kind", "");
            if ("sequencer".equals(kind)) {
                ItemStack output = storedChicken(state, "gce_dna");
                setChickenData(output, state.getStringOr("gce_dna", randomDna()),
                        true, state.getBooleanOr("gce_baby", false));
                pop(level, pos, output);
                clearMachineState(state);
            } else if ("coop".equals(kind)) {
                String first = state.getStringOr("gce_parent_a", "");
                String second = state.getStringOr("gce_parent_b", "");
                if (!validDna(first) || !validDna(second)) {
                    clearMachineState(state);
                } else {
                    ItemStack baby = SlimefunItems.stack(POCKET_CHICKEN);
                    setChickenData(baby, breedDna(first, second), false, true);
                    pop(level, pos, baby);
                    state.putLong("gce_due", level.getGameTime() + 1200);
                }
            } else if ("excitation".equals(kind)) {
                String dna = state.getStringOr("gce_dna", "");
                int type = typing(dna);
                Ingredient product = PRODUCTS.get(type);
                if (validDna(dna) && product != null) {
                    ItemStack output = product.stack();
                    if (!output.isEmpty() && output.getItem() != Items.BARRIER) {
                        pop(level, pos, output);
                    }
                    state.putLong("gce_due", level.getGameTime() + productionTicks(dna, machineSpeed(id)));
                } else {
                    clearMachineState(state);
                }
            } else {
                clearMachineState(state);
            }
            storage.touchMachines();
        }
    }

    private static void storeChicken(
            CompoundTag state, String dnaKey, String dna,
            String learnedKey, boolean learned, String babyKey, boolean baby,
            ItemStack source) {
        state.putString(dnaKey, dna);
        state.putBoolean(learnedKey, learned);
        state.putBoolean(babyKey, baby);
        ItemStack one = source.copy();
        one.setCount(1);
        state.put(dnaKey + ENTITY_ITEM_SUFFIX,
                com.slimefun.fabric.electric.Electric.encodeStack(one));
    }

    private static ItemStack storedChicken(CompoundTag state, String dnaKey) {
        CompoundTag encoded = state.getCompound(dnaKey + ENTITY_ITEM_SUFFIX).orElse(null);
        if (encoded != null) {
            ItemStack stored = com.slimefun.fabric.electric.Electric.decodeStack(encoded);
            if (POCKET_CHICKEN.equals(SlimefunItems.idOf(stored))) {
                return stored;
            }
        }
        return SlimefunItems.stack(POCKET_CHICKEN);
    }

    private static void clearMachineState(CompoundTag state) {
        for (String key : new String[] {
            "gce_dna", "gce_learned", "gce_baby", "gce_parent_a",
            "gce_parent_a_learned", "gce_parent_a_baby", "gce_parent_b",
            "gce_parent_b_learned", "gce_parent_b_baby", "gce_due", "gce_kind",
            "gce_dna" + ENTITY_ITEM_SUFFIX, "gce_parent_a" + ENTITY_ITEM_SUFFIX,
            "gce_parent_b" + ENTITY_ITEM_SUFFIX
        }) {
            state.remove(key);
        }
    }

    private static void pop(ServerLevel level, BlockPos pos, ItemStack stack) {
        if (!stack.isEmpty()) {
            Block.popResource(level, pos.above(), stack);
        }
    }

    private static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    private static String getOrCreateDna(ItemStack stack) {
        String dna = stackData(stack).getStringOr(DNA_KEY, "");
        if (!validDna(dna)) {
            dna = randomDna();
            setChickenData(stack, dna, isLearned(stack), chickenIsBaby(stack));
        }
        return dna;
    }

    private static boolean isLearned(ItemStack stack) {
        return stackData(stack).getBooleanOr(LEARNED_KEY, false);
    }

    private static boolean chickenIsBaby(ItemStack stack) {
        return stackData(stack).getBooleanOr(BABY_KEY, false);
    }

    private static CompoundTag stackData(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag();
    }

    private static void setChickenData(
            ItemStack stack, String dna, boolean learned, boolean baby) {
        CompoundTag tag = stackData(stack);
        tag.putString(DNA_KEY, dna);
        tag.putBoolean(LEARNED_KEY, learned);
        tag.putBoolean(BABY_KEY, baby);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        refreshPocketLore(stack);
    }

    private static void refreshPocketLore(ItemStack stack) {
        CompoundTag data = stackData(stack);
        CompoundTag entityData = data.getCompound(ENTITY_DATA_KEY).orElse(null);
        double health = entityData == null ? 4.0 : entityData.getFloatOr("Health", 4.0F);
        int fireTicks = entityData == null ? 0 : entityData.getIntOr("Fire", 0);
        Component entityName = entityData == null ? null : componentTag(entityData, "CustomName");
        boolean baby = data.getBooleanOr(BABY_KEY, false);
        String dna = data.getStringOr(DNA_KEY, "");
        boolean learned = data.getBooleanOr(LEARNED_KEY, false);

        java.util.List<Component> lines = new java.util.ArrayList<>();
        lines.add(Component.empty());
        lines.add(loreValue("Health: ", String.format(java.util.Locale.ROOT, "%.1f", health)));
        if (entityName != null) {
            lines.add(loreValue("Name: ", entityName.getString()));
        }
        if (fireTicks > 0) {
            lines.add(loreText("On Fire: ✓"));
        }
        if (baby) {
            lines.add(loreText("Baby: ✓"));
        }
        if (learned && validDna(dna)) {
            lines.add(loreValue("DNA: ", dna));
            lines.add(loreValue("Type: ", typeDisplayName(typing(dna)) + " Chicken"));
        }
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    private static Component componentTag(CompoundTag tag, String key) {
        Tag value = tag.get(key);
        if (value == null) {
            return null;
        }
        return ComponentSerialization.CODEC.parse(NbtOps.INSTANCE, value).result().orElse(null);
    }

    private static Component loreValue(String label, String value) {
        return Component.empty()
                .append(Component.literal(label).withStyle(ChatFormatting.GRAY))
                .append(Component.literal(value).withStyle(ChatFormatting.YELLOW))
                .withStyle(style -> style.withItalic(false));
    }

    private static Component loreText(String text) {
        return Component.literal(text).withStyle(ChatFormatting.GRAY)
                .withStyle(style -> style.withItalic(false));
    }

    private static String typeDisplayName(int typing) {
        if (typing < 0 || typing >= TYPE_KEYS.length) {
            return "Unknown";
        }
        StringBuilder out = new StringBuilder();
        for (String word : TYPE_KEYS[typing].toLowerCase(java.util.Locale.ROOT).split("_")) {
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    private static String randomDna() {
        char[] alleles = new char[12];
        for (int locus = 0; locus < LOCI.length; locus++) {
            alleles[locus * 2] = Character.toUpperCase(LOCI[locus].charAt(0));
            alleles[locus * 2 + 1] = Character.toUpperCase(LOCI[locus].charAt(0));
        }
        int first = ThreadLocalRandom.current().nextInt(LOCI.length);
        int second;
        do {
            second = ThreadLocalRandom.current().nextInt(LOCI.length);
        } while (second == first);
        for (int locus : new int[] {first, second}) {
            if (ThreadLocalRandom.current().nextInt(100) < 30) {
                alleles[locus * 2 + 1] = LOCI[locus].charAt(0);
            }
        }
        return new String(alleles);
    }

    private static String breedDna(String first, String second) {
        char[] child = new char[12];
        for (int locus = 0; locus < LOCI.length; locus++) {
            child[locus * 2] = first.charAt(locus * 2
                    + ThreadLocalRandom.current().nextInt(2));
            child[locus * 2 + 1] = second.charAt(locus * 2
                    + ThreadLocalRandom.current().nextInt(2));
        }
        return new String(child);
    }

    private static boolean validDna(String dna) {
        if (dna.length() != 12) {
            return false;
        }
        for (int locus = 0; locus < LOCI.length; locus++) {
            char expected = LOCI[locus].charAt(0);
            if (Character.toLowerCase(dna.charAt(locus * 2)) != expected
                    || Character.toLowerCase(dna.charAt(locus * 2 + 1)) != expected) {
                return false;
            }
        }
        return true;
    }

    private static String entityDna(Chicken chicken) {
        for (String tag : chicken.entityTags()) {
            if (tag.startsWith(DNA_TAG_PREFIX)) {
                String dna = tag.substring(DNA_TAG_PREFIX.length());
                if (validDna(dna)) {
                    return dna;
                }
            }
        }
        String marker = chicken.getCustomName() == null ? "" : chicken.getCustomName().getString();
        if (marker.startsWith(ENTITY_NAME_PREFIX)) {
            String dna = marker.substring(ENTITY_NAME_PREFIX.length())
                    .replaceFirst(":learned$", "");
            if (validDna(dna)) {
                return dna;
            }
        }
        return randomDna();
    }

    private static int typing(String dna) {
        int type = 0;
        for (int locus = 0; locus < LOCI.length; locus++) {
            if (Character.isUpperCase(dna.charAt(locus * 2))
                    || Character.isUpperCase(dna.charAt(locus * 2 + 1))) {
                type |= 1 << (5 - locus);
            }
        }
        return type;
    }

    private static int tier(String dna) {
        int recessive = 0;
        for (int locus = 0; locus < LOCI.length; locus++) {
            if (Character.isLowerCase(dna.charAt(locus * 2))
                    && Character.isLowerCase(dna.charAt(locus * 2 + 1))) {
                recessive++;
            }
        }
        return recessive;
    }

    private static int strength(String dna) {
        int homozygousDominant = 0;
        for (int locus = 0; locus < LOCI.length; locus++) {
            if (Character.isUpperCase(dna.charAt(locus * 2))
                    && Character.isUpperCase(dna.charAt(locus * 2 + 1))) {
                homozygousDominant++;
            }
        }
        return homozygousDominant;
    }

    private static boolean isExcitationChamber(String id) {
        return EXCITATION_CHAMBER.equals(id) || EXCITATION_CHAMBER_2.equals(id)
                || EXCITATION_CHAMBER_3.equals(id);
    }

    private static int machineSpeed(String id) {
        return EXCITATION_CHAMBER_3.equals(id) ? 10
                : EXCITATION_CHAMBER_2.equals(id) ? 2 : 1;
    }

    private static int productionTicks(String dna, int speed) {
        // Upstream default: (14 seconds + one second per recessive type locus
        // - two seconds per homozygous-dominant locus) / machine speed.
        // MachineRecipe seconds use integer division; a zero-length operation
        // effectively completes on the next machine tick.
        int seconds = (14 + tier(dna) - 2 * strength(dna)) / speed;
        return Math.max(1, 20 * seconds);
    }
}
