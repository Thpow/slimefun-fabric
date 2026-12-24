package com.slimefun.fabric;

import com.slimefun.fabric.item.Gadgets;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Forcefield dome target/toggle and powered barrier lifecycle. */
final class FoxyField {
    private static final int ENERGY = 6000;
    private static final int TOGGLE_COOLDOWN_TICKS = 200;
    private static final String PREFIX = "Forcefield: ";
    private static final String ACTIVE = "foxyFieldActive";
    private static final String BLOCKS = "foxyFieldBlocks";

    static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer p) || level.isClientSide()) return InteractionResult.PASS;
            var held = player.getItemInHand(hand);
            if (!"REMOTE_CONTROLLER".equals(SlimefunItems.idOf(held))) return InteractionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            if (!"FORCEFIELD_DOME".equals(SlimefunBlocks.idAt(level, pos))) return InteractionResult.PASS;
            if (!FoxyMachinesMechanics.enabled(p, "REMOTE_CONTROLLER")) return InteractionResult.FAIL;
            if (player.isShiftKeyDown()) {
                FoxyWands.label(held, PREFIX, level.dimension().identifier()+";"+pos.asLong());
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Forcefield target selected"));
            } else {
                toggle(level, pos, p);
            }
            return InteractionResult.SUCCESS;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer p) || level.isClientSide()) return InteractionResult.PASS;
            var held = player.getItemInHand(hand);
            if (!"REMOTE_CONTROLLER".equals(SlimefunItems.idOf(held))) return InteractionResult.PASS;
            String[] target = FoxyWands.read(held, PREFIX).split(";", 2);
            if (target.length != 2 || !target[0].equals(level.dimension().identifier().toString())) return InteractionResult.FAIL;
            try { toggle(level, BlockPos.of(Long.parseLong(target[1])), p); }
            catch (NumberFormatException ignored) { return InteractionResult.FAIL; }
            return InteractionResult.SUCCESS;
        });
        // Upstream RemoteControllerListener cancels nametag interactions
        // whenever the controller is held in the other hand.
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register(
                (player, level, hand, entity, hit) -> {
                    if (level.isClientSide()) return InteractionResult.PASS;
                    var held = player.getItemInHand(hand);
                    var other = player.getOffhandItem();
                    if (held.is(net.minecraft.world.item.Items.NAME_TAG)
                            && "REMOTE_CONTROLLER".equals(SlimefunItems.idOf(other))) {
                        return InteractionResult.FAIL;
                    }
                    return InteractionResult.PASS;
                });
    }

    static boolean power(ServerLevel level, net.minecraft.nbt.CompoundTag state, String key) {
        if (!state.getBooleanOr(ACTIVE, false)) return false;
        // Electric.tick has already reserved and charged this machine's 6000 J.
        return true;
    }

    private static void toggle(net.minecraft.world.level.Level level, BlockPos pos, ServerPlayer player) {
        if (!(level instanceof ServerLevel server)) return;
        String key = posKey(level, pos);
        var state = SlimefunStorage.get(server.getServer()).machineState(key);
        long now = server.getGameTime();
        long nextToggle = state.getLongOr("foxyFieldNextToggle", 0L);
        if (now < nextToggle) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You must wait at least 10 seconds before activating the dome again."));
            return;
        }
        if (state.getBooleanOr(ACTIVE, false)) {
            clear(server, state);
            state.putBoolean(ACTIVE, false);
            state.putLong("foxyFieldNextToggle", now + TOGGLE_COOLDOWN_TICKS);
            SlimefunStorage.get(server.getServer()).touchMachines();
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("The dome has been deactivated."));
            return;
        }
        var storage = SlimefunStorage.get(server.getServer());
        if (storage.charge(key) < ENERGY) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("You don't have enough energy."));
            return;
        }
        state.putString("owner", player.getUUID().toString());
        state.putString("foxyMachinePos", Long.toString(pos.asLong()));
        List<BlockPos> changed = new ArrayList<>();
        for (int y=-32;y<=32;y++) for(int x=-32;x<=32;x++) for(int z=-32;z<=32;z++) {
            if ((int)Math.floor(Math.sqrt(x*x+y*y+z*z)) != 32) continue;
            BlockPos b=pos.offset(x,y,z);
            if (!server.hasChunkAt(b) || !server.mayInteract(player,b)) continue;
            BlockState old=server.getBlockState(b);
            if (old.isAir() || old.getFluidState().isEmpty()) {
                state.putString("original:"+b.asLong(), "air");
                server.setBlockAndUpdate(b, Blocks.BARRIER.defaultBlockState());
                changed.add(b);
            }
        }
        var list=new net.minecraft.nbt.ListTag();
        for(var b:changed) list.add(net.minecraft.nbt.LongTag.valueOf(b.asLong()));
        state.put(BLOCKS,list);
        state.putBoolean(ACTIVE,true);
        state.putLong("foxyFieldNextToggle", now + TOGGLE_COOLDOWN_TICKS);
        storage.touchMachines();
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("The dome has been activated."));
    }

    private static void clear(ServerLevel level, net.minecraft.nbt.CompoundTag state) {
        for (var tag: state.getListOrEmpty(BLOCKS)) {
            var pos=BlockPos.of(tag.asLong().orElse(0L));
            if (level.hasChunkAt(pos) && level.getBlockState(pos).is(Blocks.BARRIER)) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        state.remove(BLOCKS);
    }
    private static String posKey(net.minecraft.world.level.Level level, BlockPos pos) {
        return level.dimension().identifier()+";"+pos.getX()+";"+pos.getY()+";"+pos.getZ();
    }
    private FoxyField() {}
}
