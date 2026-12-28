package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.guide.GuideMenu;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class FluffyMachinesElevator {
    static final String ID = "ALTERNATE_ELEVATOR_PLATE";
    private static final Map<ServerPlayer, BlockPos> ON_PLATE = new WeakHashMap<>();
    private static final Map<ServerPlayer, BlockPos> LAST_CHECKED_POS = new WeakHashMap<>();

    private static boolean owner(ServerPlayer p, BlockPos pos) {
        return ID.equals(SlimefunBlocks.idAt(p.level(), pos)) && p.getUUID().toString().equals(
                SlimefunStorage.get(p.level().getServer()).blockOwner(p.level().dimension().identifier().toString(),
                        pos.getX(), pos.getY(), pos.getZ()));
    }

    static void edit(ServerPlayer p, BlockPos pos) {
        if (!owner(p, pos)) return;
        var level = p.level();
        var storage = SlimefunStorage.get(level.getServer());
        String key = Electric.posKey(level.dimension().identifier().toString(), pos);
        var menu = new SimpleContainer(54);
        var tag = new ItemStack(Items.NAME_TAG);
        tag.set(DataComponents.CUSTOM_NAME, Component.literal("Edit: " + storage.machineState(key).getStringOr("floor", "Floor #0")));
        menu.setItem(4, tag);
        Map<Integer, Runnable> actions = new HashMap<>();
        actions.put(4, () -> {
            p.closeContainer();
            p.sendSystemMessage(Component.literal("Enter the floor name in chat."));
            ChatInput.await(p, name -> {
                if (p.level() != level || !owner(p, pos)) return;
                storage.machineState(key).putString("floor", name);
                storage.touchMachines();
                edit(p, pos);
            });
        });
        p.openMenu(new SimpleMenuProvider((sync, inv, user) -> new GuideMenu(sync, inv, menu, actions),
                Component.literal("Elevator Settings")));
    }

    static void step(ServerPlayer p) {
        var level = p.level();
        BlockPos pos = p.blockPosition();
        // Elevator plates are edge-triggered. Without this position cache the
        // per-player tick performed a chunk lookup for every stationary player;
        // large test batches (and busy servers) spent the whole server thread
        // rechecking players who had not moved.
        if (pos.equals(LAST_CHECKED_POS.get(p))) {
            return;
        }
        LAST_CHECKED_POS.put(p, pos);
        if (p.isSpectator() || !ID.equals(SlimefunBlocks.idAt(level, pos))
                || !Addons.isEnabled("fluffymachines")
                || SlimefunItems.disabledFor(level.getServer(), ID)
                || !level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE)) {
            ON_PLATE.remove(p);
            return;
        }
        if (pos.equals(ON_PLATE.put(p, pos))) return;
        var storage = SlimefunStorage.get(level.getServer());
        var menu = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        int slot = 0;
        for (int y = level.getMaxY(); y >= level.getMinY() && slot < 54; y--) {
            var target = new BlockPos(pos.getX(), y, pos.getZ());
            if (!ID.equals(SlimefunBlocks.idAt(level, target))) continue;
            String key = Electric.posKey(level.dimension().identifier().toString(), target);
            String name = storage.machineState(key).getStringOr("floor", "Floor #0");
            boolean current = target.equals(pos);
            var icon = new ItemStack(current ? Items.EMERALD : Items.IRON_INGOT);
            icon.set(DataComponents.CUSTOM_NAME, Component.literal((current ? "Current: " : "Travel to: ") + name));
            menu.setItem(slot, icon);
            if (!current) actions.put(slot, () -> {
                p.closeContainer();
                if (p.level() != level || !p.blockPosition().equals(pos) || !ID.equals(SlimefunBlocks.idAt(level, target))) return;
                if (p.teleportTo(level, target.getX()+0.5, target.getY()+0.4, target.getZ()+0.5, Set.of(),
                        net.minecraft.util.Mth.wrapDegrees(p.getYRot()+180), p.getXRot(), true)) {
                    ON_PLATE.put(p, target);
                    p.sendSystemMessage(Component.literal(name));
                }
            });
            slot++;
        }
        if (slot < 2) p.sendSystemMessage(Component.literal("No elevator destinations."));
        else p.openMenu(new SimpleMenuProvider((sync, inv, user) -> new GuideMenu(sync, inv, menu, actions), Component.literal("Elevator")));
    }
}
