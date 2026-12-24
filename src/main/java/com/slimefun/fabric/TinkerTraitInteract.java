package com.slimefun.fabric;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Port of upstream InteractionEvents trait handlers (right/left click with a
 * Tinker's tool or while wearing Tinker's armour). Grid binding and Infinity
 * charge are shown in item lore. Third-party protection hooks are not ported.
 */
public final class TinkerTraitInteract {

    private TinkerTraitInteract() {}

    public static void register(Map<String, TinkerTraits.TraitHandler> handlers) {
        handlers.put("InteractionEvents.rodSmithium", TinkerTraitInteract::rodSmithium);
        handlers.put("InteractionEvents.headTessMat", TinkerTraitInteract::headTessMat);
        handlers.put("InteractionEvents.rodGhostly", TinkerTraitInteract::rodGhostly);
        handlers.put("InteractionEvents.bindVex", TinkerTraitInteract::bindVex);
        handlers.put("InteractionEvents.plateInfinity", TinkerTraitInteract::plateInfinity);
        handlers.put("InteractionEvents.linksEarth", TinkerTraitInteract::linksEarth);
        handlers.put("InteractionEvents.rodRefinedIron", TinkerTraitInteract::rodRefinedIron);
        handlers.put("InteractionEvents.plateRefinedIron", TinkerTraitInteract::plateRefinedIron);
        handlers.put("InteractionEvents.linksIridium", TinkerTraitInteract::linksIridium);
        handlers.put("InteractionEvents.headBoomerite", TinkerTraitInteract::headBoomerite);
        handlers.put("InteractionEvents.headSefirite", TinkerTraitInteract::headSefirite);
        handlers.put("InteractionEvents.linksUltimaninium", TinkerTraitInteract::linksUltimaninium);
    }

    static void rodSmithium(TinkerTraits.Friend friend) {
        var player = friend.player;
        ItemStack stack = friend.activeStack;
        if (player.isShiftKeyDown()) {
            if (TinkerTraits.onCooldown(stack, "haste_burst")) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Haste Burst is on cooldown!"));
            } else {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Haste Burst is active"));
                TinkerTraitBlockBreak.HASTE_BURST_END.put(player.getUUID(), System.currentTimeMillis() + 30000);
                TinkerTraits.setCooldown(stack, "haste_burst", 300000);
            }
        }
    }

    static void headTessMat(TinkerTraits.Friend friend) {
        friend.hypercube++;
        if (friend.hypercube < 2) {
            return;
        }
        var player = friend.player;
        ItemStack stack = friend.activeStack;
        var data = stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY);
        if (player.isShiftKeyDown()) {
            String serialized = player.getX() + "," + player.getY() + "," + player.getZ();
            final String value = serialized;
            stack.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.EMPTY,
                    custom -> custom.update(tag -> tag.putString("hypercube_loc", value)));
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Location set!"));
        } else {
            if (TinkerTraits.onCooldown(stack, "hypercube")) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Recall is on cooldown!"));
                return;
            }
            String stored = data.copyTag().getString("hypercube_loc").orElse("");
            if (stored.isEmpty()) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "You have not yet set a location to recall to!"));
                return;
            }
            String[] parts = stored.split(",");
            player.teleportTo(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]));
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Whoosh!"));
            TinkerTraits.setCooldown(stack, "hypercube", 300000);
        }
    }

    static void rodGhostly(TinkerTraits.Friend friend) {
        friend.hypercube++;
    }

    static void bindVex(TinkerTraits.Friend friend) {
        var player = friend.player;
        ItemStack tool = friend.tool != null ? friend.tool : friend.activeStack;
        if (TinkerTraits.onCooldown(tool, "NOCLIP")) {
            return;
        }
        int rndX = ThreadLocalRandom.current().nextInt(-25, 26);
        int rndY = ThreadLocalRandom.current().nextInt(0, 5);
        int rndZ = ThreadLocalRandom.current().nextInt(-25, 26);
        double x = player.getX() + rndX;
        double y = player.getY() + rndY;
        double z = player.getZ() + rndZ;
        if (player.level().getBlockState(BlockPos.containing(x, y, z)).isAir()) {
            player.teleportTo(x, y, z);
            TinkerTraits.setCooldown(tool, "NOCLIP", 300000);
        } else {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Couldn't teleport! Try again."));
        }
    }

    static void plateInfinity(TinkerTraits.Friend friend) {
        double charge = TinkerTraits.infinityCharge(friend.activeStack);
        if (charge > 0) {
            TinkerTraits.setInfinityCharge(friend.activeStack, 0);
        }
        if (charge <= 1) {
            return;
        }
        ServerLevel level = friend.player.level();
        var damageSource = level.damageSources().playerAttack(friend.player);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                friend.player.getBoundingBox().inflate(3), entity -> entity != friend.player)) {
            entity.hurtServer(level, damageSource, (float) Math.floor(charge));
            level.sendParticles(ParticleTypes.CLOUD, entity.getX(), entity.getY(), entity.getZ(),
                    4, 0, 0, 0, 0);
        }
    }

    static void linksEarth(TinkerTraits.Friend friend) {
        var player = friend.player;
        ItemStack stack = friend.activeStack;
        if (TinkerTraits.onCooldown(stack, "natural")) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("It's Natural is on cooldown"));
            return;
        }
        ServerLevel level = (ServerLevel) player.level();
        List<Animal> animals = level.getEntitiesOfClass(Animal.class,
                player.getBoundingBox().inflate(3, 3, 3));
        if (animals.size() >= 2) {
            int first = ThreadLocalRandom.current().nextInt(animals.size());
            int second = first == animals.size() - 1 ? 0 : first + 1;
            animals.get(first).setInLove(null);
            animals.get(second).setInLove(null);
        }
        TinkerTraits.setCooldown(stack, "natural", 2 * 60000L);
    }

    static void rodRefinedIron(TinkerTraits.Friend friend) {
        friend.manners = 1;
    }

    static void plateRefinedIron(TinkerTraits.Friend friend) {
        friend.kingsman++;
        if (friend.manners <= 0 || friend.kingsman < 4) {
            return;
        }
        var player = friend.player;
        ItemStack helmet = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
        if (helmet.isEmpty()) {
            return;
        }
        if (!TinkerTraits.onCooldown(helmet, "kingsman")) {
            KingsmanSpam.start(player);
            TinkerTraits.setCooldown(helmet, "kingsman", 20 * 60000L);
        } else {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("This ability is on cooldown."));
        }
    }

    static void linksIridium(TinkerTraits.Friend friend) {
        // upstream: drains the hidden store into Rechargeable slimefun items in
        // the player's inventory, topping each up in turn until the store empties.
        ItemStack armor = friend.activeStack;
        if (armor.isEmpty()) {
            return;
        }
        net.minecraft.world.item.component.CustomData data = armor.get(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (data == null) {
            return;
        }
        net.minecraft.nbt.CompoundTag tag = data.copyTag();
        int amount = tag.getInt("tinker_unconventional").orElse(0);
        if (amount <= 0) {
            return;
        }
        for (int slot = 0; slot < friend.player.getInventory().getContainerSize(); slot++) {
            ItemStack inv = friend.player.getInventory().getItem(slot);
            if (inv.isEmpty()) {
                continue;
            }
            float max = com.slimefun.fabric.ItemCharge.capacityOf(inv);
            if (max <= 0) {
                continue;
            }
            float charge = com.slimefun.fabric.ItemCharge.getCharge(inv);
            float needed = max - charge;
            if (needed <= 0) {
                continue;
            }
            if (amount > needed) {
                com.slimefun.fabric.ItemCharge.setCharge(inv, max, max);
                amount -= (int) needed;
            } else {
                com.slimefun.fabric.ItemCharge.setCharge(inv, charge + amount, max);
                amount = 0;
            }
            if (amount <= 0) {
                break;
            }
        }
        tag.putInt("tinker_unconventional", amount);
        armor.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(tag));
    }

    static void headBoomerite(TinkerTraits.Friend friend) {
        var player = friend.player;
        ServerLevel level = (ServerLevel) player.level();
        var hit = player.pick(5, 0, false);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
            return;
        }
        Direction face = blockHit.getDirection();
        if (face == Direction.UP || face == Direction.DOWN) {
            return;
        }
        BlockPos place = blockHit.getBlockPos().relative(face);
        if (!level.getBlockState(place).isAir()) {
            return;
        }
        BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, face);
        level.setBlockAndUpdate(place, ladder);
    }

    static void headSefirite(TinkerTraits.Friend friend) {
        var player = friend.player;
        ItemStack tool = friend.activeStack;
        if (TinkerTraits.onCooldown(tool, "celebrate")) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("This ability is on cooldown."));
            return;
        }
        ServerLevel level = (ServerLevel) player.level();
        var hit = player.pick(5, 0, false);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
            return;
        }
        BlockPos place = blockHit.getBlockPos().above();
        if (!level.getBlockState(place).isAir()) {
            return;
        }
        level.setBlockAndUpdate(place, net.minecraft.world.level.block.Blocks.DYED_CANDLE_CAKE.black().defaultBlockState());
        TinkerTraits.setCooldown(tool, "celebrate", 3600000);
    }

    static void linksUltimaninium(TinkerTraits.Friend friend) {
        var player = friend.player;
        if (!"head".equals(friend.activeElement) || !player.getMainHandItem().isEmpty()) {
            return;
        }
        ServerLevel level = player.level();
        if (friend.interaction == TinkerTraits.Interaction.LEFT_BLOCK && player.isShiftKeyDown()) {
            BlockPos pos = friend.blockPos;
            if (pos == null || !level.mayInteract(player, pos)
                    || !"NTW_GRID".equals(SlimefunBlocks.idAt(level, pos))) {
                player.sendSystemMessage(Component.literal("Must be set to a Network Grid (not crafting grid)."));
                return;
            }
            NetworksMechanics.bindRemote(friend.activeStack,
                    com.slimefun.fabric.electric.Electric.posKey(level.dimension().identifier().toString(), pos));
            player.sendSystemMessage(Component.literal("Grid has been bound to the helmet."));
        } else if (friend.interaction == TinkerTraits.Interaction.LEFT_AIR) {
            NetworksMechanics.openBoundGrid(player, level, friend.activeStack, -1);
        }
    }

    /** Upstream KingsmanSpam: particle spam around the player for 10 ticks. */
    public static final class KingsmanSpam {
        private static final List<long[]> ACTIVE = new java.util.ArrayList<>();
        private static final List<net.minecraft.server.level.ServerPlayer> PLAYERS = new java.util.ArrayList<>();

        static void start(net.minecraft.server.level.ServerPlayer player) {
            ACTIVE.add(new long[] {0});
            PLAYERS.add(player);
        }

        public static void tick() {
            for (int i = ACTIVE.size() - 1; i >= 0; i--) {
                var player = PLAYERS.get(i);
                long ticks = ACTIVE.get(i)[0];
                ServerLevel level = (ServerLevel) player.level();
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 1, player.getZ(),
                        10, 0.5, 0.5, 0.5, 0.1);
                if (++ticks >= 10) {
                    ACTIVE.remove(i);
                    PLAYERS.remove(i);
                } else {
                    ACTIVE.get(i)[0] = ticks;
                }
            }
        }
    }
}
