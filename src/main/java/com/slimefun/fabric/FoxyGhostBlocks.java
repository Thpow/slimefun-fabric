package com.slimefun.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.slimefun.fabric.mixin.FoxyGhostBlockInvoker;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class FoxyGhostBlocks {
    private static final String TAG = "foxymachines:ghost_block";
    private static final String PREFIX = "GHOST_BLOCK_";
    private static final String GROUP = "foxy_ghost_blocks";
    private static final Set<Block> EXCLUDED = Set.of(Blocks.BARRIER, Blocks.SPAWNER, Blocks.COMMAND_BLOCK,
            Blocks.STRUCTURE_BLOCK, Blocks.REPEATING_COMMAND_BLOCK, Blocks.CHAIN_COMMAND_BLOCK, Blocks.JIGSAW);

    private FoxyGhostBlocks() {}

    static void addDefinitions(JsonObject addon) {
        JsonObject group = new JsonObject();
        group.addProperty("key", GROUP);
        group.add("name", text("Foxy Machines - Ghost Blocks", 5636090));
        addon.getAsJsonObject("groups").add(GROUP, group);
        for (Block block : BuiltInRegistries.BLOCK) {
            var key = BuiltInRegistries.BLOCK.getKey(block);
            var state = block.defaultBlockState();
            if (!"minecraft".equals(key.getNamespace()) || !(block.asItem() instanceof BlockItem item)
                    || item.getBlock() != block || !state.isSolid()
                    || !state.isRedstoneConductor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                    || EXCLUDED.contains(block)) continue;
            String base = key.getPath().toUpperCase(Locale.ROOT);
            String id = PREFIX + base;
            String name = key.getPath().replace('_', ' ');
            JsonObject def = new JsonObject();
            def.addProperty("base", base);
            def.add("name", text("Ghost Block: " + Character.toUpperCase(name.charAt(0)) + name.substring(1), 16755200));
            JsonArray lore = new JsonArray();
            lore.add(text("", 16777215));
            lore.add(text("An intangible block.", 11184810));
            def.add("lore_en", lore);
            addon.getAsJsonObject("items").add(id, def);
            JsonObject recipe = new JsonObject();
            recipe.addProperty("type", "ENHANCED_CRAFTING_TABLE");
            recipe.addProperty("group", GROUP);
            recipe.addProperty("out", id);
            JsonArray grid = new JsonArray();
            for (int i = 0; i < 9; i++) {
                JsonObject ingredient = new JsonObject();
                if (i == 4) ingredient.addProperty("item", base);
                else ingredient.addProperty("sf", i == 3 || i == 5 ? "MAGICAL_GLASS" : "BILLON_INGOT");
                grid.add(ingredient);
            }
            recipe.add("grid", grid);
            addon.getAsJsonArray("recipes").add(recipe);
        }
    }

    private static JsonObject text(String name, int color) {
        JsonObject text = new JsonObject();
        text.addProperty("text", name);
        text.addProperty("color", color);
        return text;
    }

    static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayer p) || !(world instanceof ServerLevel level) || p.isSpectator()) {
                return InteractionResult.PASS;
            }
            var stack = p.getItemInHand(hand);
            String id = SlimefunItems.idOf(stack);
            if (id == null || !id.startsWith(PREFIX) || !(stack.getItem() instanceof BlockItem item)) {
                return InteractionResult.PASS;
            }
            if (!p.mayBuild() && !stack.canPlaceOnBlockInAdventureMode(
                    new BlockInWorld(level, hit.getBlockPos(), false))) return InteractionResult.FAIL;
            var pos = hit.getBlockPos().relative(hit.getDirection());
            if (!FoxyMachinesMechanics.enabled(p, id) || !level.mayInteract(p, pos)) return InteractionResult.FAIL;
            var center = Vec3.atBottomCenterOf(pos);
            if (!level.getEntities(null, AABB.ofSize(center, .02, .02, .02)).isEmpty()) return InteractionResult.FAIL;
            var ghost = FoxyGhostBlockInvoker.slimefun$newFallingBlock(level, center.x, center.y, center.z,
                    item.getBlock().defaultBlockState());
            ghost.setNoGravity(true);
            ghost.setDeltaMovement(Vec3.ZERO);
            ghost.dropItem = false;
            ghost.addTag(TAG);
            if (!level.addFreshEntity(ghost)) return InteractionResult.FAIL;
            stack.shrink(1);
            return InteractionResult.SUCCESS_SERVER;
        });
        UseEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (!(player instanceof ServerPlayer p) || !(world instanceof ServerLevel level)
                    || p.isSpectator() || !isGhost(target)
                    || !"GHOST_BLOCK_REMOVER".equals(SlimefunItems.idOf(p.getItemInHand(hand)))) {
                return InteractionResult.PASS;
            }
            if (!FoxyMachinesMechanics.enabled(p, "GHOST_BLOCK_REMOVER")
                    || !level.mayInteract(p, target.blockPosition())) return InteractionResult.FAIL;
            var block = ((FallingBlockEntity) target).getBlockState().getBlock();
            String id = PREFIX + BuiltInRegistries.BLOCK.getKey(block).getPath().toUpperCase(Locale.ROOT);
            Block.popResource(level, target.blockPosition(), SlimefunItems.stack(id));
            target.discard();
            return InteractionResult.SUCCESS_SERVER;
        });
    }

    public static boolean isGhost(Entity entity) {
        return entity instanceof FallingBlockEntity && entity.entityTags().contains(TAG);
    }
}
