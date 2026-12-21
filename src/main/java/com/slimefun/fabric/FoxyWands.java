package com.slimefun.fabric;

import com.slimefun.fabric.item.Gadgets;
import java.util.ArrayList;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.*;

final class FoxyWands {
    static void register() {
        AttackBlockCallback.EVENT.register((p, l, h, pos, face) -> {
            ItemStack stack = p.getItemInHand(h);
            if (!(p instanceof ServerPlayer sp) || !"POSITION_SELECTOR".equals(SlimefunItems.idOf(stack)))
                return InteractionResult.PASS;
            if (!p.isSpectator() && FoxyMachinesMechanics.enabled(sp, "POSITION_SELECTOR"))
                select(sp, stack, pos, "Primary");
            return InteractionResult.FAIL;
        });
        UseBlockCallback.EVENT.register((p,l,h,hit) -> use(p, p.getItemInHand(h), hit.getBlockPos()));
        UseItemCallback.EVENT.register((p,l,h) -> use(p, p.getItemInHand(h), null));
    }

    private static void select(ServerPlayer p, ItemStack tool, BlockPos pos, String key) {
        if (!Gadgets.removeCharge(tool, 4)) return;
        var storage = SlimefunStorage.get(p.level().getServer());
        var tag = storage.machineState("foxy:selection:" + p.getUUID());
        tag.putLong(key, pos.asLong());
        tag.putString(key + "World", p.level().dimension().identifier().toString());
        storage.touchMachines();
        p.sendSystemMessage(Component.literal(key + " position set to " + pos.toShortString()));
    }

    static void label(ItemStack stack, String prefix, String value) {
        var lines = new ArrayList<>(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lines.removeIf(line -> line.getString().startsWith(prefix));
        lines.add(Component.literal(prefix + value));
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    static String read(ItemStack stack, String prefix) {
        for (var line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(prefix)) return text.substring(prefix.length());
        }
        return "";
    }

    private static boolean allowed(Block block) {
        var state = block.defaultBlockState();
        return !state.hasBlockEntity() && !state.is(Blocks.BARRIER) && !state.isAir()
                && (state.canOcclude() && state.isSolidRender() || block instanceof LeavesBlock
                || block == Blocks.GLASS || block == Blocks.TINTED_GLASS || block instanceof StainedGlassBlock);
    }

    private static InteractionResult use(Player player, ItemStack tool, BlockPos clicked) {
        if (!(player instanceof ServerPlayer p) || !p.mayBuild() || p.isSpectator()) return InteractionResult.PASS;
        String id = SlimefunItems.idOf(tool);
        boolean sponge = "SPONGE_WAND".equals(id);
        if (!sponge && !"FILL_WAND".equals(id) && !"POSITION_SELECTOR".equals(id)) return InteractionResult.PASS;
        if (!FoxyMachinesMechanics.enabled(p, id)) return InteractionResult.FAIL;
        var level = p.level();
        if (id.equals("POSITION_SELECTOR")) {
            if (clicked != null) select(p, tool, clicked, "Secondary");
        } else if (!sponge && clicked != null && p.isShiftKeyDown()) {
            Block block = level.getBlockState(clicked).getBlock();
            if (allowed(block)) label(tool, "Material: ", BuiltInRegistries.BLOCK.getKey(block).toString());
        } else {
            Block block = Blocks.AIR;
            if (!sponge) {
                var key = Identifier.tryParse(read(tool, "Material: "));
                if (key == null || !allowed(block = BuiltInRegistries.BLOCK.getValue(key))) return InteractionResult.FAIL;
            }
            apply(p, tool, block, sponge);
        }
        return InteractionResult.SUCCESS;
    }

    private static void apply(ServerPlayer p, ItemStack tool, Block block, boolean sponge) {
        var level = p.level();
        var tag = SlimefunStorage.get(level.getServer()).machineState("foxy:selection:" + p.getUUID());
        String world = level.dimension().identifier().toString();
        if (!world.equals(tag.getStringOr("PrimaryWorld", "")) || !world.equals(tag.getStringOr("SecondaryWorld", ""))) return;
        BlockPos a = BlockPos.of(tag.getLongOr("Primary", 0)), b = BlockPos.of(tag.getLongOr("Secondary", 0));
        long volume = (1L + Math.abs(a.getX()-b.getX())) * (1L + Math.abs(a.getY()-b.getY())) * (1L + Math.abs(a.getZ()-b.getZ()));
        if (volume > (sponge ? 16384 : 4096)) return;
        var targets = new ArrayList<BlockPos>();
        for (BlockPos pos : BlockPos.betweenClosed(a, b)) {
            if (!level.hasChunkAt(pos) || !level.mayInteract(p, pos) || SlimefunBlocks.idAt(level, pos) != null) continue;
            var state = level.getBlockState(pos);
            if (sponge ? state.getBlock() instanceof LiquidBlock : state.isAir()) targets.add(pos.immutable());
        }
        if (targets.isEmpty()) return;
        int needed = sponge ? 0 : targets.size();
        var materials = new ArrayList<ItemStack>();
        for (int i = 0; i < 36 && needed > 0; i++) {
            var stack = p.getInventory().getItem(i);
            if (ItemStack.isSameItemSameComponents(stack, block.asItem().getDefaultInstance())) {
                materials.add(stack);
                needed -= stack.getCount();
            }
        }
        if (needed > 0 || !Gadgets.removeCharge(tool, targets.size() * (sponge ? .24f : .4f))) return;
        int left = targets.size();
        for (var stack : materials) left -= stack.split(Math.min(left, stack.getCount())).getCount();
        for (var pos : targets) level.setBlockAndUpdate(pos, block.defaultBlockState());
    }
}
