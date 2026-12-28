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
import net.minecraft.world.phys.Vec3;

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
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.REVERSE_PORTAL,
                        pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 10, 0.15, 0.15, 0.15, 0.02);
                RitualFx.sound(sl, pos, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.5f, 0.7f);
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
        if (level instanceof ServerLevel sl) {
            offeringFeedback(sl, storage, dim, pos);
        }
        return InteractionResult.FAIL;
    }

    /**
     * Progressive offering feedback: a teal swirl ascending the pedestal and a
     * chime whose pitch rises with the number of filled pedestals in the
     * surrounding ring. When the ring of a nearby altar is fully loaded, a
     * constellation preview pulses once over that altar — the "ready" hint.
     */
    private static void offeringFeedback(ServerLevel level, SlimefunStorage storage, String dim, BlockPos pos) {
        RitualFx.helix(level, Vec3.atBottomCenterOf(pos.above()).add(0, 0.1, 0),
                0.45, 1.0, 10, level.getGameTime() * 0.35, ParticleTypes.GLOW);
        int filled = 0;
        BlockPos ringAltar = null;
        for (BlockPos off : PEDESTAL_OFFSETS) {
            // A pedestal at `pos` belongs to the altar at pos - off if that
            // altar's ring offset +off reaches back here.
            BlockPos altar = pos.subtract(off);
            if (!"ANCIENT_ALTAR".equals(SlimefunBlocks.idAt(level, altar))) {
                continue;
            }
            int count = 0;
            for (BlockPos ringOff : PEDESTAL_OFFSETS) {
                BlockPos p = altar.offset(ringOff);
                if ("ANCIENT_PEDESTAL".equals(SlimefunBlocks.idAt(level, p))
                        && !storage.pedestalItem(dim, p.getX(), p.getY(), p.getZ()).isEmpty()) {
                    count++;
                }
            }
            filled = Math.max(filled, count);
            if (count == 8) {
                ringAltar = altar;
            }
        }
        RitualFx.sound(level, pos, SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 0.9f + filled * 0.12f);
        if (ringAltar != null) {
            Vec3 center = Vec3.atBottomCenterOf(ringAltar).add(0, 2.3, 0);
            RitualFx.constellation(level, center, 2.2, 8, 8, 0.4, ParticleTypes.END_ROD, ParticleTypes.ENCHANT);
            RitualFx.sound(level, ringAltar, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8f, 1.2f);
        }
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
            rejectFx(level, altarPos);
            return InteractionResult.FAIL;
        }

        SlimefunRecipes.GridRecipe recipe = matchAltar(catalyst, inputs);
        if (recipe == null) {
            int filled = (int) inputs.stream().filter(s -> !s.isEmpty()).count();
            if (filled < 8) {
                player.sendSystemMessage(Component.literal(
                        "The ring is incomplete — " + filled + "/8 pedestals hold offerings."));
            } else {
                player.sendSystemMessage(Component.literal(
                        "The offerings do not align with any known ritual."));
            }
            rejectFx(level, altarPos);
            return InteractionResult.FAIL;
        }
        if (recipe.out().sfId() != null && !Researches.isUnlocked(player, recipe.out().sfId())) {
            player.sendSystemMessage(Component.literal("You have not researched this yet."));
            rejectFx(level, altarPos);
            return InteractionResult.FAIL;
        }

        ItemStack output = ritualOutput(recipe, catalyst);
        if (!player.isCreative()) {
            player.getMainHandItem().shrink(1);
        }
        level.playSound(null, altarPos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.7f, 1.4f);
        if (level instanceof ServerLevel sl) {
            Vec3 center = Vec3.atBottomCenterOf(altarPos).add(0, 1.4, 0);
            RitualFx.shockwave(sl, center, 2.6, ParticleTypes.END_ROD);
            RitualFx.constellation(sl, center.add(0, 0.9, 0), 2.2, 8, 1, 0.0,
                    ParticleTypes.END_ROD, ParticleTypes.ENCHANT);
            RitualFx.sound(sl, altarPos, SoundEvents.BEACON_ACTIVATE, 0.5f, 1.6f);
        }
        RITUALS.add(new Ritual(level.dimension(), altarPos, pedestals, output, 0));
        return InteractionResult.FAIL;
    }

    /** Rejection feedback: a dim smoke ring collapsing onto the altar and a low discordant tone. */
    private static void rejectFx(Level level, BlockPos altarPos) {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        Vec3 center = Vec3.atBottomCenterOf(altarPos).add(0, 1.3, 0);
        RitualFx.orbit(sl, center, 1.6, 10, 0.0, ParticleTypes.LARGE_SMOKE);
        RitualFx.sound(sl, altarPos, SoundEvents.BEACON_DEACTIVATE, 0.4f, 0.6f);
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
            if (cat == null) {
                continue;
            }
            // The ascension catalyst is exact even for seals: the ingredient ladder
            // exists for gated crafts, and spending a higher seal on a lower rite
            // would silently destroy progression.
            boolean catalystMatches = Ingredient.isSeal(cat.sfId())
                    ? cat.sfId().equals(SlimefunItems.idOf(catalyst))
                    : cat.matches(catalyst);
            if (!catalystMatches) {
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

            // The altar block itself being broken cancels the ritual instead of
            // silently consuming the remaining offerings into nothing.
            if (!"ANCIENT_ALTAR".equals(SlimefunBlocks.idAt(level, r.altar()))) {
                cancelFx(level, r.altar());
                rituals.remove();
                continue;
            }

            int stage = step / STEP_DELAY;
            int consumed = Math.max(0, (stage - 1) / 4);
            double progress = Math.min(1.0, (double) step / (TOTAL_STEPS * STEP_DELAY));
            orbitFx(level, r.altar(), step, progress, consumed);

            if (step % STEP_DELAY != 0) {
                continue;
            }

            // One ritual stage every STEP_DELAY ticks; a pedestal is consumed every
            // 4 stages (8 pedestals by stage 32), and the output drops at stage 36.
            if (!lockedItemsPresent(level, r, (stage - 1) / 4)) {
                cancelFx(level, r.altar());
                rituals.remove();
                continue;
            }
            if (stage <= 32) {
                if (stage % 4 == 0) {
                    consumePedestal(level, r.offerings().get(stage / 4 - 1).pos(), r.altar(), stage / 4);
                }
                sparkle(level, r.altar(), stage);
            }
            if (step >= TOTAL_STEPS * STEP_DELAY) {
                dropAt(level, r.altar().above(), r.output().copy());
                level.playSound(null, r.altar(), SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.BLOCKS, 1.0f, 1.0f);
                finishFx(level, r.altar());
                rituals.remove();
            }
        }
    }

    /**
     * Continuous ritual choreography, bounded at a dozen particles per tick:
     * a teal orbit ring contracting toward the altar as the ritual progresses,
     * plus the constellation of consumed offerings assembling overhead.
     */
    private static void orbitFx(ServerLevel level, BlockPos altar, int step, double progress, int consumed) {
        Vec3 center = Vec3.atBottomCenterOf(altar);
        double radius = 3.2 - progress * 2.0;
        double phase = step * 0.22;
        double height = 1.15 + Math.sin(step * 0.05) * 0.15;
        RitualFx.orbit(level, center.add(0, height, 0), radius, 8, phase, ParticleTypes.GLOW);
        if (step % 2 == 0) {
            RitualFx.constellation(level, center.add(0, 2.3, 0), 2.2, 8, Math.min(8, consumed + 1),
                    step * 0.02, ParticleTypes.END_ROD, ParticleTypes.ENCHANT);
        }
    }

    /** Cancellation: the constellation collapses inward in dark smoke and the beacon dies. */
    private static void cancelFx(ServerLevel level, BlockPos altar) {
        Vec3 center = Vec3.atBottomCenterOf(altar).add(0, 1.4, 0);
        RitualFx.shockwave(level, center, 2.4, ParticleTypes.LARGE_SMOKE);
        RitualFx.orbit(level, center.add(0, 0.9, 0), 2.2, 8, 0.3, ParticleTypes.SQUID_INK);
        level.sendParticles(ParticleTypes.ASH, center.x, center.y + 0.8, center.z, 30, 1.4, 0.5, 1.4, 0.01);
        RitualFx.sound(level, altar, SoundEvents.BEACON_DEACTIVATE, 0.8f, 0.8f);
        RitualFx.sound(level, altar, SoundEvents.GLASS_BREAK, 0.5f, 0.5f);
    }

    /** Completion: ascending amethyst arpeggio, flash ring and a full constellation burst. */
    private static void finishFx(ServerLevel level, BlockPos altar) {
        Vec3 center = Vec3.atBottomCenterOf(altar).add(0, 1.4, 0);
        RitualFx.shockwave(level, center, 3.0, ParticleTypes.END_ROD);
        RitualFx.constellation(level, center.add(0, 0.9, 0), 2.2, 8, 8, 0.0,
                ParticleTypes.GLOW, ParticleTypes.END_ROD);
        RitualFx.helix(level, center, 0.8, 2.4, 16, 0.0, ParticleTypes.GLOW);
        RitualFx.sound(level, altar, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 1.5f);
        RitualFx.sound(level, altar, SoundEvents.BEACON_POWER_SELECT, 0.7f, 1.8f);
        RitualFx.sound(level, altar, SoundEvents.END_PORTAL_FRAME_FILL, 0.8f, 1.2f);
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

    private static void consumePedestal(ServerLevel level, BlockPos pos, BlockPos altar, int consumedCount) {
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
        // The offering streams along a beam from the pedestal into the altar core.
        RitualFx.beam(level,
                Vec3.atBottomCenterOf(pos).add(0, 1.2, 0),
                Vec3.atBottomCenterOf(altar).add(0, 1.5, 0),
                ParticleTypes.SCULK_SOUL);
        RitualFx.consumeBurst(level, pos, ParticleTypes.WITCH);
        RitualFx.consumeBurst(level, altar.above(), ParticleTypes.GLOW);
        level.playSound(null, pos, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.BLOCKS, 0.6f, 1.3f);
        // Pitch climbs with each consumed offering so progress is audible.
        RitualFx.sound(level, altar, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.6f, 0.9f + consumedCount * 0.12f);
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
