package com.slimefun.fabric;

import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;

public final class SlimyTreeTapsMechanics {
    private static final String MIRROR = "MAGICAL_MIRROR";

    public static void register() {
        UseBlockCallback.EVENT.register(SlimyTreeTapsMechanics::useBlock);
        UseItemCallback.EVENT.register(SlimyTreeTapsMechanics::bind);
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (player instanceof ServerPlayer sp && entity instanceof ItemFrame frame
                    && MIRROR.equals(SlimefunItems.idOf(frame.getItem()))) {
                return useFrame(sp, frame);
            }
            return InteractionResult.PASS;
        });
    }

    private static boolean usable(ServerPlayer player, String id) {
        return !player.isSpectator() && player.mayBuild() && Addons.isEnabled("slimytreetaps")
                && !SlimefunItems.disabledFor(player.level().getServer(), id) && Researches.isUnlocked(player, id);
    }

    static InteractionResult useBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        ItemStack tool = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(tool);
        if (MIRROR.equals(id)) return bind(player, level, hand);
        int chance = switch (id) {
            case "TREE_TAP" -> 12;
            case "REINFORCED_TREE_TAP" -> 24;
            case "DIAMOND_TREE_TAP" -> 32;
            case "TREE_SCRAPER" -> 16;
            case null, default -> 0;
        };
        if (chance == 0) return InteractionResult.PASS;
        var pos = hit.getBlockPos();
        var state = level.getBlockState(pos);
        if (!state.is(BlockTags.LOGS)) return InteractionResult.PASS;
        if (!usable(sp, id) || !sp.mayInteract(sp.level(), pos) || SlimefunBlocks.idAt(level, pos) != null)
            return InteractionResult.FAIL;
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (path.startsWith("stripped_")) return InteractionResult.PASS;
        var stripped = BuiltInRegistries.BLOCK.get(Identifier.withDefaultNamespace("stripped_" + path));
        if (stripped.isEmpty()) return InteractionResult.FAIL;
        level.levelEvent(2001, pos, Block.getId(state));
        if (level.getRandom().nextInt(100) < chance && level.setBlockAndUpdate(pos,
                stripped.get().value().withPropertiesOf(state))) {
            var drop = net.minecraft.world.phys.Vec3.atCenterOf(pos.relative(hit.getDirection()));
            level.addFreshEntity(new ItemEntity(level, drop.x, drop.y, drop.z,
                    SlimefunItems.stack("TREE_SCRAPER".equals(id) ? "AMBER" : "STICKY_RESIN")));
        }
        tool.hurtAndBreak(1, sp, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        return InteractionResult.SUCCESS;
    }

    static InteractionResult bind(Player player, Level level, InteractionHand hand) {
        ItemStack mirror = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp) || !MIRROR.equals(SlimefunItems.idOf(mirror))) return InteractionResult.PASS;
        if (!usable(sp, MIRROR)) return InteractionResult.FAIL;
        sp.sendSystemMessage(Component.literal("Type a name for this mirror in chat."));
        ChatInput.await(sp, name -> {
            if (sp.getItemInHand(hand) != mirror || name.isBlank() || !usable(sp, MIRROR)) return;
            mirror.set(DataComponents.CUSTOM_NAME, Component.literal(name).withColor(0x55ffff));
            mirror.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal(sp.level().dimension().identifier().toString()),
                    Component.literal(sp.getX() + " " + sp.getY() + " " + sp.getZ()),
                    Component.literal(sp.getYRot() + " " + sp.getXRot()),
                    Component.literal("Use in an item frame • Cost: 1 Ender Pearl"))));
        });
        return InteractionResult.SUCCESS;
    }

    static InteractionResult useFrame(ServerPlayer sp, ItemFrame frame) {
        if (!usable(sp, MIRROR)) return InteractionResult.FAIL;
        var lines = frame.getItem().getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
        if (lines.size() != 4) return InteractionResult.FAIL;
        for (var dest : sp.level().getServer().getAllLevels()) {
            if (!dest.dimension().identifier().toString().equals(lines.get(0).getString())) continue;
            String[] xyz = lines.get(1).getString().split(" ");
            String[] angles = lines.get(2).getString().split(" ");
            if (xyz.length != 3 || angles.length != 2) return InteractionResult.FAIL;
            for (int i = 0; i < 36; i++) {
                var pearl = sp.getInventory().getItem(i);
                if (!ItemStack.isSameItemSameComponents(pearl, new ItemStack(Items.ENDER_PEARL))) continue;
                try {
                    if (sp.teleportTo(dest, Double.parseDouble(xyz[0]), Double.parseDouble(xyz[1]),
                            Double.parseDouble(xyz[2]), Set.of(), Float.parseFloat(angles[0]),
                            Float.parseFloat(angles[1]), true)) pearl.shrink(1);
                } catch (NumberFormatException invalid) {
                    return InteractionResult.FAIL;
                }
                return InteractionResult.SUCCESS;
            }
            sp.sendSystemMessage(Component.literal("You need at least one Ender Pearl to teleport!"));
        }
        return InteractionResult.FAIL;
    }
}
