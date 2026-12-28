package com.slimefun.fabric.crafting;

import com.slimefun.fabric.Consumables;
import com.slimefun.fabric.EntityLookup;
import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The Ancient Altar: an ENCHANTING_TABLE slimefun block surrounded by 8
 * ANCIENT_PEDESTAL dispensers at octagon offsets. Pedestals hold single
 * items shown as floating ItemDisplays; right-clicking the altar with the
 * recipe catalyst starts the ritual.
 */
public final class AncientAltar {

    private static final BlockPos[] PEDESTAL_OFFSETS = {
        new BlockPos(2, 0, -2), new BlockPos(3, 0, 0), new BlockPos(2, 0, 2), new BlockPos(0, 0, 3),
        new BlockPos(-2, 0, 2), new BlockPos(-3, 0, 0), new BlockPos(-2, 0, -2), new BlockPos(0, 0, -3)
    };

    private static final int STEP_DELAY = 8; // ticks between ritual steps
    private static final int TOTAL_STEPS = 36; // matches AncientAltarTask

    private record Offering(BlockPos pos, String display, ItemStack stack) {}

    private record Ritual(ResourceKey<Level> dim, BlockPos altar, List<Offering> offerings, ItemStack output, int step) {}

    private static final List<Ritual> RITUALS = new ArrayList<>();

    public static void register() {
        UseBlockCallback.EVENT.register(AncientAltar::onUse);
        ServerTickEvents.END_SERVER_TICK.register(AncientAltar::tick);
    }

    private static InteractionResult onUse(
            Player player, Level level, net.minecraft.world.InteractionHand hand, BlockHitResult hitResult) {
        if (level.isClientSide() || hand != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hitResult.getBlockPos();
        String id = SlimefunBlocks.idAt(level, pos);
        if (("ANCIENT_PEDESTAL".equals(id) || "ANCIENT_ALTAR".equals(id))
                && RITUALS.stream().anyMatch(r -> r.dim().equals(level.dimension())
                        && (r.altar().equals(pos) || r.offerings().stream().anyMatch(o -> o.pos().equals(pos))))) {
            return InteractionResult.FAIL;
        }
        if ("ANCIENT_PEDESTAL".equals(id)) {
            return usePedestal(player, level, pos);
        }
        if ("ANCIENT_ALTAR".equals(id)) {
            return useAltar(player, level, pos);
        }
        return InteractionResult.PASS;
    }

    // ---------------- pedestal ----------------

    private static InteractionResult usePedestal(Player player, Level level, BlockPos pos) {
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = dimKey(level);
        ItemStack held = storage.pedestalItem(dim, pos.getX(), pos.getY(), pos.getZ());

        if (!held.isEmpty()) {
            // Take the item back.
            removeDisplay(level, storage.pedestalDisplay(dim, pos.getX(), pos.getY(), pos.getZ()));
            storage.clearPedestal(dim, pos.getX(), pos.getY(), pos.getZ());
            if (!player.getInventory().add(held)) {
                dropAt(level, pos.above(), held);
            }
            return InteractionResult.FAIL;
        }

        ItemStack hand = player.getMainHandItem();
        if (hand.isEmpty()) {
            return InteractionResult.FAIL;
        }
        if (!level.getBlockState(pos.above()).isAir()) {
            player.sendSystemMessage(Component.literal("The pedestal is obstructed."));
            return InteractionResult.FAIL;
        }

        ItemStack displayStack = hand.copyWithCount(1);
        @SuppressWarnings("unchecked")
        EntityType<Display.ItemDisplay> type =
                (EntityType<Display.ItemDisplay>) (EntityType<?>) BuiltInRegistries.ENTITY_TYPE
                        .getValue(net.minecraft.resources.Identifier.withDefaultNamespace("item_display"));
        Display.ItemDisplay display = new Display.ItemDisplay(type, level);
        display.getSlot(0).set(displayStack);
        display.snapTo(pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5);
        // upstream uses a dropped-item entity mounted on the pedestal — small,
        // flat-ish. An untransformed ItemDisplay renders block items a full
        // block high and occludes the altar; scale to item-entity size.
        display.setTransformation(new com.mojang.math.Transformation(
                new org.joml.Vector3f(0f, -0.25f, 0f),
                new org.joml.Quaternionf(),
                new org.joml.Vector3f(0.5f, 0.5f, 0.5f),
                new org.joml.Quaternionf()));
        display.setNoGravity(true);
        level.addFreshEntity(display);
        storage.setPedestal(
                dim, pos.getX(), pos.getY(), pos.getZ(), displayStack, display.getUUID().toString());
        if (!player.isCreative()) {
            hand.shrink(1);
        }
        return InteractionResult.FAIL;
    }

    // ---------------- altar ----------------

    private static InteractionResult useAltar(Player player, Level level, BlockPos altarPos) {
        ItemStack catalyst = player.getMainHandItem().copyWithCount(1);
        if (catalyst.isEmpty()) {
            player.sendSystemMessage(Component.literal("Hold the catalyst item in your hand."));
            return InteractionResult.FAIL;
        }

        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = dimKey(level);
        List<Offering> pedestals = new ArrayList<>();
        List<ItemStack> inputs = new ArrayList<>();
        for (BlockPos off : PEDESTAL_OFFSETS) {
            BlockPos p = altarPos.offset(off);
            if (!"ANCIENT_PEDESTAL".equals(SlimefunBlocks.idAt(level, p))) {
                continue;
            }
            ItemStack stack = storage.pedestalItem(dim, p.getX(), p.getY(), p.getZ());
            pedestals.add(new Offering(p, storage.pedestalDisplay(dim, p.getX(), p.getY(), p.getZ()), stack));
            inputs.add(stack);
        }

        if (pedestals.size() != 8) {
            player.sendSystemMessage(Component.literal(
                    "The altar needs 8 Ancient Pedestals (" + pedestals.size() + " found)."));
            return InteractionResult.FAIL;
        }

        SlimefunRecipes.GridRecipe recipe = matchAltar(catalyst, inputs);
        if (recipe == null) {
            player.sendSystemMessage(Component.literal("Unknown recipe."));
            return InteractionResult.FAIL;
        }
        if (recipe.out().sfId() != null && !Researches.isUnlocked(player, recipe.out().sfId())) {
            player.sendSystemMessage(Component.literal("You have not researched this yet."));
            return InteractionResult.FAIL;
        }

        ItemStack output = ritualOutput(recipe, catalyst);
        if (!player.isCreative()) {
            player.getMainHandItem().shrink(1);
        }
        level.playSound(null, altarPos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.7f, 1.4f);
        RITUALS.add(new Ritual(level.dimension(), altarPos, pedestals, output, 0));
        return InteractionResult.FAIL;
    }

    /** A broken spawner for a Bukkit entity enum name, or empty if there is no such entity. */
    public static ItemStack brokenSpawner(String bukkitEntity) {
        String mob = bukkitEntity.toLowerCase(java.util.Locale.ROOT);
        if ("mushroom_cow".equals(mob)) {
            mob = "mooshroom";
        }
        if (EntityLookup.byId(mob) == null) {
            return ItemStack.EMPTY;
        }
        ItemStack spawner = SlimefunItems.stack("BROKEN_SPAWNER");
        Consumables.applySpawnerEntity(spawner, "minecraft:" + mob);
        return spawner;
    }

    /** The recipe result, carrying over spawner entity types like SF4's AncientAltarListener. */
    public static ItemStack ritualOutput(SlimefunRecipes.GridRecipe recipe, ItemStack catalyst) {
        ItemStack output = recipe.out().stack();
        String outputId = recipe.out().sfId();
        if (outputId != null && outputId.endsWith("_BROKEN_SPAWNER")
                && !"BROKEN_SPAWNER".equals(outputId)) {
            // SoulJars registers mob-specific broken-spawner display items,
            // but upstream supplies the typed core BrokenSpawner as the
            // recipe output. Infer the Bukkit entity enum baked into the
            // display id, with the one Bukkit/vanilla naming mismatch.
            ItemStack typed = brokenSpawner(
                    outputId.substring(0, outputId.length() - "_BROKEN_SPAWNER".length()));
            if (!typed.isEmpty()) {
                output = typed;
            }
        }
        if ("REINFORCED_SPAWNER".equals(recipe.out().sfId())
                && "BROKEN_SPAWNER".equals(SlimefunItems.idOf(catalyst))) {
            // SF4 AncientAltarListener special case: the altar recipe is only
            // a typeless template; the repaired spawner keeps the entity type
            // visible on the broken spawner, defaulting to pig for legacy items.
            String entity = Consumables.spawnerEntity(catalyst);
            Consumables.applySpawnerEntity(output, entity != null ? entity : "minecraft:pig");
        }
        return output;
    }

    /** Rotational match: the 8 pedestal items may start at any offset of the ring. */
    public static SlimefunRecipes.GridRecipe matchAltar(ItemStack catalyst, List<ItemStack> inputs) {
        if (inputs.size() != 8 || inputs.stream().anyMatch(ItemStack::isEmpty)) return null;
        for (SlimefunRecipes.GridRecipe recipe : SlimefunRecipes.gridRecipes("ANCIENT_ALTAR")) {
            Ingredient cat = recipe.grid()[4];
            if (cat == null || !cat.matches(catalyst)) {
                continue;
            }
            int[] ring = {0, 1, 2, 5, 8, 7, 6, 3}; // AltarRecipe's pedestal order
            for (int rot = 0; rot < 8; rot++) {
                boolean ok = true;
                for (int j = 0; j < 8; j++) {
                    Ingredient in = recipe.grid()[ring[(rot + j) % 8]];
                    ItemStack actual = inputs.get(j);
                    if (in == null || !in.matches(actual)) {
                        ok = false;
                        break;
                    }
                }
                if (ok) {
                    return recipe;
                }
            }
        }
        return null;
    }

    // ---------------- ritual ticking ----------------

    private static void tick(net.minecraft.server.MinecraftServer server) {
        var rituals = RITUALS.listIterator();
        while (rituals.hasNext()) {
            Ritual r = rituals.next();
            ServerLevel level = server.getLevel(r.dim());
            if (level == null) {
                rituals.remove();
                continue;
            }

            int step = r.step() + 1;
            rituals.set(new Ritual(r.dim(), r.altar(), r.offerings(), r.output(), step));
            if (step % STEP_DELAY != 0) {
                continue;
            }

            // One ritual stage every STEP_DELAY ticks; a pedestal is consumed every
            // 4 stages (8 pedestals by stage 32), and the output drops at stage 36.
            int stage = step / STEP_DELAY;
            if (!lockedItemsPresent(level, r, (stage - 1) / 4)) {
                rituals.remove();
                continue;
            }
            if (stage <= 32) {
                if (stage % 4 == 0) {
                    consumePedestal(level, r.offerings().get(stage / 4 - 1).pos());
                }
                sparkle(level, r.altar(), stage);
            }
            if (step >= TOTAL_STEPS * STEP_DELAY) {
                dropAt(level, r.altar().above(), r.output().copy());
                level.playSound(null, r.altar(), SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.BLOCKS, 1.0f, 1.0f);
                rituals.remove();
            }
        }
    }

    private static boolean lockedItemsPresent(ServerLevel level, Ritual ritual, int consumed) {
        var storage = SlimefunStorage.get(level.getServer());
        String dim = dimKey(level);
        for (int i = consumed; i < ritual.offerings().size(); i++) {
            Offering offering = ritual.offerings().get(i);
            BlockPos p = offering.pos();
            if (!offering.display().equals(storage.pedestalDisplay(dim, p.getX(), p.getY(), p.getZ()))
                    || !ItemStack.matches(offering.stack(), storage.pedestalItem(dim, p.getX(), p.getY(), p.getZ()))) {
                return false;
            }
            if (!offering.display().isEmpty()) {
                Entity display = level.getEntity(UUID.fromString(offering.display()));
                if (display == null || display.distanceToSqr(p.getX() + 0.5, p.getY() + 1.1, p.getZ() + 0.5) > 0.1) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void consumePedestal(ServerLevel level, BlockPos pos) {
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = dimKey(level);
        // Horizons seals are never consumed by the crafts they gate: the pedestal
        // keeps the seal (and its display) while the ritual completes.
        String offered = SlimefunItems.idOf(storage.pedestalItem(dim, pos.getX(), pos.getY(), pos.getZ()));
        if (offered != null && offered.startsWith("HZ_SEAL_")) {
            level.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                    20, 0.2, 0.2, 0.2, 0.02);
            return;
        }
        removeDisplay(level, storage.pedestalDisplay(dim, pos.getX(), pos.getY(), pos.getZ()));
        storage.clearPedestal(dim, pos.getX(), pos.getY(), pos.getZ());
        level.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                20, 0.2, 0.2, 0.2, 0.02);
        level.playSound(null, pos, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.BLOCKS, 0.6f, 1.3f);
    }

    private static void sparkle(ServerLevel level, BlockPos altar, int stage) {
        level.sendParticles(ParticleTypes.ENCHANT,
                altar.getX() + 0.5, altar.getY() + 1.3, altar.getZ() + 0.5,
                12 + stage * 3, 1.2, 0.4, 1.2, 0.05);
    }

    private static void removeDisplay(Level level, String uuid) {
        if (uuid.isEmpty() || !(level instanceof ServerLevel sl)) {
            return;
        }
        Entity e = sl.getEntity(UUID.fromString(uuid));
        if (e != null) {
            e.discard();
        }
    }

    private static void dropAt(Level level, BlockPos pos, ItemStack stack) {
        level.addFreshEntity(new ItemEntity(
                level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack));
    }

    private static String dimKey(Level level) {
        return level.dimension().identifier().toString();
    }
}
