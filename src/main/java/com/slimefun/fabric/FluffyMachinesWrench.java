package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.item.Gadgets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * FluffyMachines wrenches. Upstream FluffyWrench instantly breaks Slimefun
 * energy-network components, cargo nodes/managers and trash cans on either
 * left or right click, subject to a 250 ms anti-dupe cooldown. Golden and
 * diamond wrenches cost one durability; the carbonado wrench is electric and
 * costs 1 J from its 5000 J charge. The broken block drops its Slimefun item
 * and stored machine contents through the same storage cleanup used by the
 * electric break path.
 */
final class FluffyMachinesWrench {

    private static final int WRENCH_DELAY_MS = 250;
    private static final Map<UUID, Long> COOLDOWNS = new HashMap<>();

    private FluffyMachinesWrench() {}

    static boolean isWrench(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return "FLUFFY_WRENCH".equals(id) || "REINFORCED_FLUFFY_WRENCH".equals(id)
                || "CARBONADO_FLUFFY_WRENCH".equals(id);
    }

    /** Try a wrench click. Returns true only when the click is consumed. */
    static boolean use(ServerPlayer player, ServerLevel level, BlockPos pos) {
        ItemStack wrench = player.getMainHandItem();
        String wrenchId = SlimefunItems.idOf(wrench);
        if (!isWrench(wrench) || isWrench(player.getOffhandItem())
                || !Addons.isEnabled("fluffymachines")
                || SlimefunItems.disabledFor(level.getServer(), wrenchId)
                || !Researches.isUnlocked(player, wrenchId)) {
            return false;
        }

        long now = System.currentTimeMillis();
        Long last = COOLDOWNS.get(player.getUUID());
        if (last != null && now - last < WRENCH_DELAY_MS) {
            return false;
        }
        COOLDOWNS.put(player.getUUID(), now);

        String targetId = SlimefunBlocks.idAt(level, pos);
        if (!compatible(targetId)) {
            return false;
        }

        if ("CARBONADO_FLUFFY_WRENCH".equals(wrenchId)) {
            if (!Gadgets.removeCharge(wrench, 1)) {
                return false;
            }
        } else {
            wrench.hurtAndBreak(1, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        }
        breakSlimefunBlock(player, level, pos, targetId);
        return true;
    }

    private static boolean compatible(String id) {
        return id != null && (Electric.isElectric(id)
                || id.startsWith("CARGO_NODE")
                || "CARGO_MANAGER".equals(id)
                || "TRASH_CAN_BLOCK".equals(id));
    }

    private static void breakSlimefunBlock(ServerPlayer player, ServerLevel level, BlockPos pos,
            String targetId) {
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        String key = Electric.posKey(dim, pos);
        CompoundTag state = storage.machineState(key).copy();
        boolean drop = !player.gameMode().isCreative();
        // Level.destroyBlock's drop path does not reach the slimefun drop
        // mixin reliably, so drop the slimefun item the same way the mixin
        // would and remove the block without vanilla drops.
        if (drop && SlimefunItems.get(targetId) != null
                && !Mechanics.suppressSelfDrop(targetId)) {
            net.minecraft.world.level.block.Block.popResource(level, pos,
                    SlimefunItems.stack(targetId));
        }
        level.destroyBlock(pos, false, player);
        if (drop) {
            Electric.dropStateItems(level, pos, state);
        }
        Holograms.clear(level, state);
        storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.clearMachineState(key);
        storage.clearCharge(key);
    }
}
