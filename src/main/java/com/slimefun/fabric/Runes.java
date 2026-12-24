package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * The rune drop rituals (SoulboundRune, EnchantmentRune) and the
 * VillagerRune's profession reset. A dropped rune searches for a compatible
 * item entity within 1.5 blocks, strikes visual lightning after ~20 ticks,
 * and completes the ritual 10 ticks later — matching the source delays.
 */
public final class Runes {

    private static final double RANGE = 1.5;
    private static final String SOULBOUND = "ANCIENT_RUNE_SOULBOUND";
    private static final String ENCHANTMENT = "ANCIENT_RUNE_ENCHANTMENT";
    private static final String VILLAGER = "ANCIENT_RUNE_VILLAGERS";

    private record Ritual(String dim, java.util.UUID rune, java.util.UUID target, long applyTick, boolean soulbound) {}

    private static final List<Ritual> PENDING = new ArrayList<>();

    public static void register() {
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide()
                    || !(entity instanceof Villager villager)
                    || !VILLAGER.equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            if (villager.getVillagerData().profession().is(VillagerProfession.NONE)
                    || villager.getVillagerData().profession().is(VillagerProfession.NITWIT)) {
                return net.minecraft.world.InteractionResult.FAIL;
            }
            // Upstream VillagerRune: creative players do not consume the rune.
            if (!player.isCreative()) {
                player.getItemInHand(hand).shrink(1);
            }
            var professions = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION);
            villager.setVillagerData(villager.getVillagerData()
                    .withProfession(professions.getOrThrow(VillagerProfession.NONE))
                    .withLevel(1));
            villager.setVillagerXp(0);
            level.playSound(null, villager.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CURE,
                    SoundSource.NEUTRAL, 1.0f, 1.2f);
            return net.minecraft.world.InteractionResult.FAIL;
        });
        ServerTickEvents.END_SERVER_TICK.register(Runes::tick);
    }

    private static void tick(net.minecraft.server.MinecraftServer server) {
        for (var level : server.getAllLevels()) {
            scanLevel(level, server.getTickCount());
        }
        applyPending(server);
    }

    /** A dropped rune older than ~1s attracts a compatible dropped item. */
    private static void scanLevel(net.minecraft.server.level.ServerLevel level, int tick) {
        for (Entity e : level.getAllEntities()) {
            // Upstream schedules a single activation 20 ticks after the rune is
            // dropped - if no compatible item is in range at that moment the
            // ritual never happens (no continuous retries).
            if (!(e instanceof ItemEntity rune) || rune.getAge() != 20) {
                continue;
            }
            String id = SlimefunItems.idOf(rune.getItem());
            boolean soulbound = SOULBOUND.equals(id);
            if (!soulbound && !ENCHANTMENT.equals(id)) {
                continue;
            }
            if (PENDING.stream().anyMatch(r -> r.rune().equals(rune.getUUID()))) {
                continue;
            }
            AABB box = rune.getBoundingBox().inflate(RANGE);
            for (Entity other : level.getEntities(rune, box)) {
                if (!(other instanceof ItemEntity item)) {
                    continue;
                }
                ItemStack stack = item.getItem();
                // Upstream findCompatibleItem: the target's pickup delay must have
                // expired, so items thrown together with the rune are not yet compatible.
                if (stack.getCount() != 1 || item.hasPickUpDelay() || SlimefunItems.idOf(stack) != null
                        && isRuneId(SlimefunItems.idOf(stack))) {
                    continue;
                }
                if (soulbound && SoulboundKeep.isSoulbound(stack)) {
                    continue;
                }
                if (!soulbound && !hasApplicableEnchantment(level, stack)) {
                    continue;
                }
                strikeLightning(level, rune);
                PENDING.add(new Ritual(
                        level.dimension().identifier().toString(),
                        rune.getUUID(), item.getUUID(), tick + 10, soulbound));
                break;
            }
        }
    }

    private static void applyPending(net.minecraft.server.MinecraftServer server) {
        for (int i = PENDING.size() - 1; i >= 0; i--) {
            Ritual r = PENDING.get(i);
            if (r.applyTick() > server.getTickCount()) {
                continue;
            }
            PENDING.remove(i);
            var level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    Registries.DIMENSION,
                    net.minecraft.resources.Identifier.parse(r.dim())));
            if (level == null) {
                continue;
            }
            Entity runeE = level.getEntity(r.rune());
            Entity itemE = level.getEntity(r.target());
            if (!(runeE instanceof ItemEntity rune) || !(itemE instanceof ItemEntity item)
                    || item.getItem().getCount() != 1) {
                continue;
            }
            if (r.soulbound()) {
                ItemStack stack = item.getItem();
                CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                        .copyTag();
                data.putBoolean("soulbound", true);
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
                item.discard();
                rune.discard();
                level.explode(null, item.getX(), item.getY(), item.getZ(), 0.0f,
                        net.minecraft.world.level.Level.ExplosionInteraction.NONE);
                dropNaturally(level, stack, rune.getX(), rune.getY(), rune.getZ());
            } else {
                ItemStack stack = item.getItem();
                if (applyRandomEnchantment(level, stack)) {
                    item.discard();
                    // Upstream rune.remove() consumes the whole rune entity,
                    // even if the player dropped a stack of several runes.
                    rune.discard();
                    dropNaturally(level, stack, rune.getX(), rune.getY(), rune.getZ());
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANTED_HIT,
                            rune.getX(), rune.getY() + 0.5, rune.getZ(), 8, 0.2, 0.2, 0.2, 0.02);
                }
            }
        }
    }

    private static void strikeLightning(net.minecraft.server.level.ServerLevel level, Entity at) {
        @SuppressWarnings("unchecked")
        net.minecraft.world.entity.EntityType<LightningBolt> type =
                (net.minecraft.world.entity.EntityType<LightningBolt>)
                        (net.minecraft.world.entity.EntityType<?>) EntityLookup.byId("lightning_bolt");
        LightningBolt bolt = new LightningBolt(type, level);
        bolt.setVisualOnly(true);
        bolt.snapTo(at.getX(), at.getY(), at.getZ());
        level.addFreshEntity(bolt);
    }

    private static void dropNaturally(net.minecraft.server.level.ServerLevel level, ItemStack stack,
            double x, double y, double z) {
        ItemEntity drop = new ItemEntity(level, x, y, z, stack);
        drop.setDefaultPickUpDelay();
        drop.setDeltaMovement(
                (level.getRandom().nextDouble() - 0.5) * 0.1, 0.15,
                (level.getRandom().nextDouble() - 0.5) * 0.1);
        level.addFreshEntity(drop);
    }

    private static boolean isRuneId(String id) {
        return id != null && id.startsWith("ANCIENT_RUNE_");
    }

    // ---------------- enchantment rune ----------------

    private static List<net.minecraft.core.Holder<Enchantment>> applicable(Level level, ItemStack stack) {
        var lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        List<net.minecraft.core.Holder<Enchantment>> out = new ArrayList<>();
        ItemEnchantments existing = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        for (var h : lookup.listElements().toList()) {
            Enchantment ench = h.value();
            if (h.is(net.minecraft.tags.EnchantmentTags.CURSE) || !ench.canEnchant(stack)) {
                continue;
            }
            if (existing.keySet().contains(h)) {
                continue;
            }
            boolean conflicts = false;
            for (var h2 : existing.keySet()) {
                if (!Enchantment.areCompatible(h, h2)) {
                    conflicts = true;
                    break;
                }
            }
            if (!conflicts) {
                out.add(h);
            }
        }
        return out;
    }

    private static boolean hasApplicableEnchantment(Level level, ItemStack stack) {
        return !applicable(level, stack).isEmpty();
    }

    private static boolean applyRandomEnchantment(Level level, ItemStack stack) {
        var candidates = applicable(level, stack);
        if (candidates.isEmpty()) {
            return false;
        }
        var h = candidates.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(candidates.size()));
        int lvl = 1 + java.util.concurrent.ThreadLocalRandom.current()
                .nextInt(Math.max(1, h.value().getMaxLevel()));
        var mutable = new ItemEnchantments.Mutable(
                stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
        mutable.set(h, lvl);
        stack.set(DataComponents.ENCHANTMENTS, mutable.toImmutable());
        return true;
    }
}
