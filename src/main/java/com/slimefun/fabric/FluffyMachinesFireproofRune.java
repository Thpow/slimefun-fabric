package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;

/**
 * FluffyMachines Fireproof Rune. Upstream FireproofRune: after a dropped rune
 * has existed for 20 ticks it binds the nearest compatible single-item drop
 * within 1.5 blocks with visual lightning, completes 10 ticks later with a
 * zero-power explosion, consumes both drops and recreates the item with a
 * visible red "Fireproof" lore line. Upstream then replaces burning item
 * entities for fire/fire-tick/lava/lightning damage; the Fabric port instead
 * stamps the vanilla {@code minecraft:damage_resistant} (is_fire) component
 * onto the item — the same mechanism netherite items use — so fireproof drops
 * never ignite in the first place. Burning entities that predate the stamp
 * are still replaced as a fallback.
 */
final class FluffyMachinesFireproofRune {

    private static final double RANGE = 1.5;
    private static final String ID = "FIREPROOF_RUNE";
    private static final String MARKER = "Fireproof";

    private record Ritual(String dim, java.util.UUID rune, java.util.UUID target, long applyTick) {}

    private static final List<Ritual> PENDING = new ArrayList<>();

    private FluffyMachinesFireproofRune() {}

    static void tick(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            scan(level, server.getTickCount());
            protectBurningItems(level);
        }
        apply(server);
    }

    private static void scan(ServerLevel level, int tick) {
        // Collect first: spawning the visual lightning inside the entity
        // iteration would throw a ConcurrentModificationException.
        List<net.minecraft.world.entity.item.ItemEntity> runes = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof ItemEntity rune && rune.getAge() >= 20
                    && ID.equals(SlimefunItems.idOf(rune.getItem()))
                    && PENDING.stream().noneMatch(r -> r.rune().equals(rune.getUUID()))) {
                runes.add(rune);
            }
        }
        for (ItemEntity rune : runes) {
            AABB box = rune.getBoundingBox().inflate(RANGE);
            for (Entity other : level.getEntities(rune, box)) {
                if (!(other instanceof ItemEntity item)) {
                    continue;
                }
                ItemStack stack = item.getItem();
                if (stack.getCount() != 1 || isFireproof(stack)
                        || ID.equals(SlimefunItems.idOf(stack))) {
                    continue;
                }
                strikeLightning(level, rune);
                PENDING.add(new Ritual(level.dimension().identifier().toString(),
                        rune.getUUID(), item.getUUID(), tick + 10));
                break;
            }
        }
    }

    private static void apply(MinecraftServer server) {
        for (int i = PENDING.size() - 1; i >= 0; i--) {
            Ritual ritual = PENDING.get(i);
            if (ritual.applyTick() > server.getTickCount()) {
                continue;
            }
            PENDING.remove(i);
            ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    net.minecraft.resources.Identifier.parse(ritual.dim())));
            if (level == null) {
                continue;
            }
            if (!(level.getEntity(ritual.rune()) instanceof ItemEntity rune)
                    || !(level.getEntity(ritual.target()) instanceof ItemEntity item)
                    || item.getItem().getCount() != 1) {
                continue;
            }
            ItemStack fireproof = item.getItem().copy();
            setFireproof(level, fireproof);
            item.discard();
            rune.discard();
            level.explode(null, item.getX(), item.getY(), item.getZ(), 0.0f,
                    net.minecraft.world.level.Level.ExplosionInteraction.NONE);
            level.playSound(null, item.blockPosition(),
                    net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                    net.minecraft.sounds.SoundSource.BLOCKS, 0.3f, 1.0f);
            dropNaturally(level, fireproof, item.getX(), item.getY(), item.getZ());
        }
    }

    /** Replaces burning fireproof drops, matching upstream's remove+drop strategy. */
    private static void protectBurningItems(ServerLevel level) {
        List<ItemEntity> burning = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof ItemEntity item && isFireproof(item.getItem())
                    && (item.isOnFire() || item.isInLava())) {
                burning.add(item);
            }
        }
        for (ItemEntity item : burning) {
            if (!item.isAlive()) {
                continue;
            }
            ItemStack stack = item.getItem().copy();
            var motion = item.getDeltaMovement();
            double x = item.getX();
            double y = item.getY();
            double z = item.getZ();
            item.discard();
            ItemEntity replacement = new ItemEntity(level, x, y, z, stack);
            replacement.setDeltaMovement(motion);
            replacement.setPickUpDelay(10);
            replacement.clearFire();
            level.addFreshEntity(replacement);
        }
    }

    static boolean isFireproof(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        return lore != null && lore.lines().stream()
                .anyMatch(line -> line.getString().contains(MARKER));
    }

    private static void setFireproof(ServerLevel level, ItemStack stack) {
        if (isFireproof(stack)) {
            return;
        }
        ItemLore old = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        List<Component> lines = new ArrayList<>(old.lines());
        lines.add(Component.literal(MARKER).withStyle(net.minecraft.ChatFormatting.RED));
        stack.set(DataComponents.LORE, new ItemLore(lines));
        // Vanilla mechanism behind netherite drops surviving lava.
        var damageTypes = level.registryAccess().lookupOrThrow(
                net.minecraft.core.registries.Registries.DAMAGE_TYPE);
        stack.set(DataComponents.DAMAGE_RESISTANT, new net.minecraft.world.item.component.DamageResistant(
                damageTypes.getOrThrow(net.minecraft.tags.DamageTypeTags.IS_FIRE)));
    }

    private static void strikeLightning(ServerLevel level, Entity at) {
        @SuppressWarnings("unchecked")
        net.minecraft.world.entity.EntityType<LightningBolt> type =
                (net.minecraft.world.entity.EntityType<LightningBolt>)
                        (net.minecraft.world.entity.EntityType<?>) EntityLookup.byId("lightning_bolt");
        LightningBolt bolt = new LightningBolt(type, level);
        bolt.setVisualOnly(true);
        bolt.snapTo(at.getX(), at.getY(), at.getZ());
        level.addFreshEntity(bolt);
    }

    private static void dropNaturally(ServerLevel level, ItemStack stack, double x, double y, double z) {
        ItemEntity drop = new ItemEntity(level, x, y, z, stack);
        drop.setDefaultPickUpDelay();
        drop.setDeltaMovement((level.getRandom().nextDouble() - 0.5) * 0.1, 0.15,
                (level.getRandom().nextDouble() - 0.5) * 0.1);
        level.addFreshEntity(drop);
    }
}
