package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DamageResistant;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class FluffyMachinesFireproofRune {
    private static final String ID = "FIREPROOF_RUNE";
    private static final double RANGE = 1.5;
    private static final Component MARKER = Component.literal("Fireproof").withStyle(ChatFormatting.RED);

    private record Ritual(int due, ServerPlayer player, ItemEntity rune, ItemEntity target, Vec3 origin) {}
    private static final PriorityQueue<Ritual> PENDING = new PriorityQueue<>(Comparator.comparingInt(Ritual::due));

    private FluffyMachinesFireproofRune() {}

    static void onEntityLoad(Entity entity, ServerLevel level) {
        if (entity instanceof ItemEntity rune && rune.getAge() == 0
                && Addons.isEnabled("fluffymachines") && ID.equals(SlimefunItems.idOf(rune.getItem()))
                && rune.getOwner() instanceof ServerPlayer player
                && !SlimefunItems.disabledFor(level.getServer(), ID) && Researches.isUnlocked(player, ID)) {
            PENDING.add(new Ritual(level.getServer().getTickCount() + 20, player, rune, null, null));
        }
    }

    static void clear() {
        PENDING.clear();
    }

    static void tick(MinecraftServer server) {
        int now = server.getTickCount();
        while (!PENDING.isEmpty() && PENDING.element().due() <= now) {
            Ritual ritual = PENDING.remove();
            if (ritual.target() == null) {
                activate(ritual.player(), ritual.rune(), now);
            } else {
                finish(ritual);
            }
        }
    }

    private static void activate(ServerPlayer player, ItemEntity rune, int now) {
        if (!rune.isAlive() || !ID.equals(SlimefunItems.idOf(rune.getItem()))) {
            return;
        }
        ServerLevel level = (ServerLevel) rune.level();
        Vec3 point = rune.position();
        var candidates = level.getEntitiesOfClass(ItemEntity.class, new AABB(point, point).inflate(RANGE),
                FluffyMachinesFireproofRune::compatible);
        if (candidates.isEmpty()) {
            return;
        }
        ItemEntity target = candidates.getFirst();
        if (target.getItem().getCount() != 1) {
            player.sendSystemMessage(Component.literal("Your item could not be made fireproof."));
            return;
        }
        LightningBolt lightning = new LightningBolt(EntityTypes.LIGHTNING_BOLT, level);
        lightning.setVisualOnly(true);
        lightning.snapTo(point.x, point.y, point.z);
        level.addFreshEntity(lightning);
        PENDING.add(new Ritual(now + 10, player, rune, target, point));
    }

    private static void finish(Ritual ritual) {
        ItemEntity rune = ritual.rune();
        ItemEntity target = ritual.target();
        if (!rune.isAlive() || !ID.equals(SlimefunItems.idOf(rune.getItem())) || !compatible(target)
                || target.level() != rune.level() || target.getItem().getCount() != 1) {
            ritual.player().sendSystemMessage(Component.literal("Your item could not be made fireproof."));
            return;
        }
        ServerLevel level = (ServerLevel) rune.level();
        Vec3 point = ritual.origin();
        ItemStack result = target.getItem().copy();
        var types = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE);
        DamageResistant existing = result.get(DataComponents.DAMAGE_RESISTANT);
        var resistance = Stream.concat(types.getOrThrow(DamageTypeTags.IS_FIRE).stream(),
                Stream.of(types.getOrThrow(DamageTypes.LIGHTNING_BOLT)));
        if (existing != null) {
            resistance = Stream.concat(resistance, existing.types().stream());
        }
        result.set(DataComponents.DAMAGE_RESISTANT, new DamageResistant(HolderSet.direct(resistance.distinct().toList())));
        var lore = new ArrayList<>(result.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lore.add(MARKER);
        result.set(DataComponents.LORE, new ItemLore(lore));
        target.discard();
        ItemStack remainingRunes = rune.getItem().copy();
        remainingRunes.shrink(1);
        if (remainingRunes.isEmpty()) {
            rune.discard();
        } else {
            rune.setItem(remainingRunes);
        }
        level.explode(null, point.x, point.y, point.z, 0, Level.ExplosionInteraction.NONE);
        level.playSound(null, point.x, point.y, point.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.3f, 1);
        ItemEntity drop = new ItemEntity(level, point.x, point.y, point.z, result);
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
        ritual.player().sendSystemMessage(Component.literal("Your item is now fireproof."));
    }

    private static boolean compatible(ItemEntity item) {
        ItemStack stack = item.getItem();
        return item.isAlive() && !stack.isEmpty() && !ID.equals(SlimefunItems.idOf(stack)) && !isFireproof(stack);
    }

    static boolean isFireproof(ItemStack stack) {
        return stack.get(DataComponents.DAMAGE_RESISTANT) != null
                && stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().contains(MARKER);
    }
}
