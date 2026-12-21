package com.slimefun.fabric;

import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.crafting.SlimefunRecipes.GridRecipe;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;

final class SupremeFabricators {
    private SupremeFabricators() {}

    private enum Type {
        CORE(Blocks.SHROOMLIGHT, Blocks.STAINED_GLASS.orange(), Blocks.SHROOMLIGHT,
                Blocks.IRON_BARS, Blocks.IRON_TRAPDOOR, Blocks.IRON_BARS,
                Blocks.GOLD_BLOCK, Blocks.DISPENSER, Blocks.GOLD_BLOCK),
        MAGICAL(Blocks.CRYING_OBSIDIAN, Blocks.STAINED_GLASS.purple(), Blocks.CRYING_OBSIDIAN,
                Blocks.IRON_BARS, Blocks.IRON_TRAPDOOR, Blocks.IRON_BARS,
                Blocks.NETHERITE_BLOCK, Blocks.DISPENSER, Blocks.NETHERITE_BLOCK),
        GEAR(Blocks.ENCHANTING_TABLE, Blocks.DISPENSER, Blocks.SMITHING_TABLE,
                Blocks.STAINED_GLASS_PANE.blue(), Blocks.ANVIL, Blocks.STAINED_GLASS_PANE.red(),
                Blocks.STAINED_GLASS_PANE.blue(), Blocks.BLAST_FURNACE, Blocks.STAINED_GLASS_PANE.red());

        final Block[] pattern;
        final List<GridRecipe> recipes = new ArrayList<>();
        Type(Block... pattern) { this.pattern = pattern; }

        static {
            for (var recipe : SlimefunRecipes.allGrid()) {
                String out = recipe.out().sfId();
                if (out == null || !out.startsWith("SUPREME_") || recipe.grid().length != 9) continue;
                if (out.startsWith("SUPREME_CORE_OF_") || out.startsWith("SUPREME_ATTRIBUTE_")
                        || out.startsWith("SUPREME_CETRUS_") || out.equals("SUPREME_BLEND_MACHINE")
                        || out.equals("SUPREME_SUPREME")) MAGICAL.recipes.add(recipe);
                else if (out.startsWith("SUPREME_CORE_")) CORE.recipes.add(recipe);
                else if (out.matches("SUPREME_(HELMET|CHESTPLATE|LEGGINGS|BOOTS|BOW|SWORD|SHIELD|AXE|PICKAXE|SHOVEL)_(THORNIUM|MAGIC|RARE|EPIC|LEGENDARY|SUPREME)"))
                    GEAR.recipes.add(recipe);
            }
        }

        boolean built(ServerLevel level, BlockPos pos) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int i = 0;
                while (i < 9 && level.getBlockState(pos.above(1 - i / 3).relative(d, i % 3 - 1)).is(pattern[i])) i++;
                if (i == 9) return true;
            }
            return false;
        }

        GridRecipe match(Container grid) {
            outer: for (var recipe : recipes) {
                if (recipe.out().sfId().equals("SUPREME_SWORD_SUPREME")) {
                    for (int i = 0; i < 9; i++) {
                        var stack = grid.getItem(i);
                        var need = recipe.grid()[i];
                        boolean m = need == null ? stack.isEmpty() : need.matches(stack);
                        System.out.println("SWORD_SUPREME test slot " + i + ": need=" + (need != null ? need.sfId() : "null") + ", stack=" + SlimefunItems.idOf(stack) + ", matches=" + m);
                    }
                }
                for (int i = 0; i < 9; i++) {
                    var stack = grid.getItem(i);
                    var need = recipe.grid()[i];
                    if (need == null ? !stack.isEmpty() : !need.matches(stack)) continue outer;
                    if (this == CORE && stack.getCount() != stack.getMaxStackSize()) continue outer;
                }
                return recipe;
            }
            return null;
        }

        void consume(Container grid, GridRecipe recipe) {
            for (int i = 0; i < 9; i++) if (recipe.grid()[i] != null)
                grid.removeItem(i, this == CORE ? grid.getItem(i).getMaxStackSize() : recipe.grid()[i].count());
            grid.setChanged();
        }
    }

    static boolean interact(ServerPlayer player, BlockPos center) {
        var level = player.level();
        var block = level.getBlockState(center);
        if (!block.is(Blocks.IRON_TRAPDOOR) && !block.is(Blocks.ANVIL)) return false;
        for (Type type : Type.values()) {
            if (!block.is(type.pattern[4]) || !type.built(level, center)) continue;
            boolean gear = type == Type.GEAR;
            if (!(level.getBlockEntity(gear ? center.above() : center.below()) instanceof DispenserBlockEntity grid)) return false;
            var recipe = type.match(grid);
            if (recipe == null || Addons.disabled(recipe.out().sfId()) || !Researches.isUnlocked(player, recipe.out().sfId())) return false;
            Container dest = grid;
            int slot = -1;
            if (gear) {
                if (!(level.getBlockEntity(center.below()) instanceof Container furnace) || !furnace.getItem(2).isEmpty()) return false;
                dest = furnace;
                slot = 2;
            } else {
                for (int i = 0; i < 9; i++) {
                    if (type == Type.CORE || recipe.grid()[i] == null || grid.getItem(i).getCount() == recipe.grid()[i].count()) {
                        slot = i;
                        break;
                    }
                }
                if (slot < 0) return false;
            }
            type.consume(grid, recipe);
            dest.setItem(slot, recipe.out().stack());
            dest.setChanged();
            return true;
        }
        return false;
    }

    static boolean tick(Container inv, CompoundTag state, ServerLevel level, BlockPos pos, String id) {
        Type type = id.contains("_CORE_") ? Type.CORE : id.contains("_GEAR_") ? Type.GEAR : Type.MAGICAL;
        if (state.contains("supremeCraft")) {
            var product = SlimefunItems.stack(state.getStringOr("supremeCraft", ""));
            if (!SupremeMechanics.insert(inv, 2, product, 1, false)) return false;
            if (SupremeMechanics.advance(state, Electric.machine(id).speed(), 15)) {
                boolean committed = SupremeMechanics.insert(inv, 2, product, 1, true);
                System.out.println("DEBUG GEAR INSERT COMMIT: product=" + product + ", committed=" + committed);
                state.remove("supremeCraft");
            }
            return true;
        }
        BlockPos gridPos = type == Type.GEAR ? pos.above() : pos.below();
        var stateBlock = level.getBlockState(gridPos);
        if (!stateBlock.is(Blocks.DISPENSER)
                || !(level.getBlockEntity(gridPos) instanceof DispenserBlockEntity grid)) {
            throw new IllegalStateException("Expected dispenser at " + gridPos + ", found " + stateBlock);
        }
        var recipe = type.match(grid);
        if (recipe == null) {
            return false;
        }
        var outStack = recipe.out().stack();
        if (!SupremeMechanics.insert(inv, 2, outStack, 1, false)) {
            return false;
        }
        type.consume(grid, recipe);
        state.putString("supremeCraft", recipe.out().sfId());
        state.putInt("progress", 0);
        return false;
    }
}
