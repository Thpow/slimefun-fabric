package com.slimefun.fabric;

import com.google.gson.JsonObject;
import com.slimefun.fabric.crafting.Machines;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.crafting.SlimefunRecipes.GridRecipe;
import com.slimefun.fabric.electric.Electric;
import java.util.*;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;

public final class KitchenMechanics {
    private static final Map<String, String> PREP = Map.of(
            "CHOPPING", "CHOPPED", "SLICING", "SLICED", "MASHER", "MASHED", "GRINDER", "GROUND",
            "BOILING", "BOILED", "BLENDER", "BLENDED", "FRYING", "FRIED", "GRILL", "GRILLED");
    private static final Map<String, Integer> POWER = Map.of("OVEN", 200, "FRYING", 100, "GRILL", 150);
    private static final Map<String, List<GridRecipe>> RECIPES = new HashMap<>();
    private static Machines.MachineDef kitchen;

    private KitchenMechanics() {}

    /** After recipe loading, before Electric.init/register so counters receive their own menus. */
    public static void register() {
        for (String station : POWER.keySet()) {
            JsonObject cfg = new JsonObject();
            cfg.addProperty("class", "KitchenCounter");
            cfg.addProperty("capacity", 2500);
            cfg.addProperty("energy", 50);
            cfg.addProperty("speed", 1);
            SlimefunData.electric.getAsJsonObject("machineConfig").add("CLT_COUNTER_" + station, cfg);
        }
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> hand == InteractionHand.MAIN_HAND
                ? interact(player, level, hit.getBlockPos()) : InteractionResult.PASS);
    }

    public static boolean charge(SlimefunStorage storage, String key, Electric.MachineCfg cfg) {
        int stored = storage.charge(key);
        if (stored + cfg.energy() > cfg.capacity()) return false;
        storage.setCharge(key, stored + cfg.energy());
        return true;
    }

    private static String station(GridRecipe r) {
        if ("exotic_food".equals(r.group()) && r.type().equals("ENHANCED_CRAFTING_TABLE")) return "Kitchen";
        if ("cultivation_by_products".equals(r.group())) {
            for (var entry : PREP.entrySet()) {
                if (r.out().sfId().startsWith("CLT_" + entry.getValue() + "_")) return entry.getKey();
            }
        } else if (!"cultivation_foods".equals(r.group())) return null;
        return switch (r.type()) {
            case "SMELTERY" -> "OVEN";
            case "ENHANCED_CRAFTING_TABLE" -> "FINISHING";
            default -> null;
        };
    }

    private static List<GridRecipe> recipes(String station) {
        return RECIPES.computeIfAbsent(station, key -> SlimefunRecipes.allGrid().stream()
                .filter(r -> key.equals(station(r))).toList());
    }

    static InteractionResult interact(Player player, Level level, BlockPos pos) {
        if (!(player instanceof ServerPlayer sp) || player.isSpectator() || player.isShiftKeyDown()) return InteractionResult.PASS;
        if (level.getBlockState(pos).is(Blocks.IRON_TRAPDOOR) && Addons.isEnabled("exoticgarden")) {
            if (kitchen == null) {
                var grid = SlimefunData.machines.getAsJsonObject("Kitchen").getAsJsonArray("grid");
                String[] blocks = new String[9];
                for (int i = 0; i < 9; i++) blocks[i] = grid.get(i).getAsString();
                kitchen = new Machines.MachineDef("Kitchen", blocks, "SELF", Machines.Mode.GRID, "KITCHEN");
            }
            if (!Machines.structureMatches(level, pos, kitchen)
                    || !(level.getBlockEntity(pos.below()) instanceof DispenserBlockEntity dispenser)) return InteractionResult.PASS;
            for (Direction dir : List.of(Direction.EAST, Direction.WEST, Direction.NORTH, Direction.SOUTH)) {
                if (level.getBlockEntity(pos.below().relative(dir)) instanceof FurnaceBlockEntity furnace) {
                    cook(sp, pos, "Kitchen", dispenser, furnace, 2);
                    return InteractionResult.SUCCESS;
                }
            }
        }
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null || !id.startsWith("CLT_COUNTER_") || !Addons.isEnabled("cultivation")) return InteractionResult.PASS;
        String station = id.substring("CLT_COUNTER_".length());
        if (POWER.containsKey(station) || station.equals("FINISHING")) {
            sp.openMenu(new SimpleMenuProvider((sync, inv, p) -> new CounterMenu(sync, sp, pos, station),
                    SlimefunItems.get(id).name()));
            return InteractionResult.SUCCESS;
        }
        if (!PREP.containsKey(station)) return InteractionResult.PASS;
        ItemStack held = sp.getMainHandItem();
        for (var r : recipes(station)) {
            if (r.grid()[4].matches(held) && Researches.isUnlocked(sp, r.out().sfId())) {
                if (level.addFreshEntity(new ItemEntity(level, pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5, r.out().stack()))) {
                    held.shrink(1);
                }
                break;
            }
        }
        return InteractionResult.SUCCESS;
    }

    static void cook(ServerPlayer player, BlockPos pos, String station, Container grid, Container output, int slot) {
        int cost = POWER.getOrDefault(station, 0);
        var storage = SlimefunStorage.get(player.level().getServer());
        String key = Electric.posKey(player.level().dimension().identifier().toString(), pos);
        if (storage.charge(key) < cost) {
            player.sendSystemMessage(Component.literal("Not enough power: requires " + cost + " J"));
            return;
        }
        recipe: for (var r : recipes(station)) {
            for (int i = 0; i < 9; i++) {
                var ingredient = r.grid()[i];
                ItemStack stack = grid.getItem(i);
                if (ingredient == null ? !stack.isEmpty() : !ingredient.matches(stack)) continue recipe;
            }
            if (!Researches.isUnlocked(player, r.out().sfId())) return;
            ItemStack result = r.out().stack();
            ItemStack current = output.getItem(slot);
            if (!current.isEmpty()) {
                if (!ItemStack.isSameItemSameComponents(current, result)
                        || current.getCount() + result.getCount() > result.getMaxStackSize()) {
                    player.sendSystemMessage(Component.literal("Clear the output slot first."));
                    return;
                }
                result.grow(current.getCount());
            }
            for (int i = 0; i < 9; i++) {
                ItemStack stack = grid.getItem(i);
                if (stack.isEmpty()) continue;
                boolean bucket = stack.is(Items.MILK_BUCKET) || (!station.equals("Kitchen")
                        && (stack.is(Items.WATER_BUCKET) || stack.is(Items.LAVA_BUCKET) || stack.is(Items.BUCKET)));
                if (bucket && !(station.equals("OVEN") && SlimefunItems.idOf(stack) != null)) {
                    grid.setItem(i, new ItemStack(Items.BUCKET));
                } else grid.removeItem(i, r.grid()[i].count());
            }
            output.setItem(slot, result);
            grid.setChanged();
            output.setChanged();
            // Upstream complex oven checks charge but only simple machines debit it.
            if (cost > 0 && !station.equals("OVEN")) storage.setCharge(key, storage.charge(key) - cost);
            return;
        }
        player.sendSystemMessage(Component.literal("No matching recipe."));
    }

    private static final class CounterMenu extends AbstractContainerMenu {
        private final SimpleContainer contents = new SimpleContainer(10);
        private final BlockPos pos;
        private final String station;
        private final Level level;

        CounterMenu(int sync, ServerPlayer player, BlockPos pos, String station) {
            super(MenuType.GENERIC_9x3, sync);
            this.pos = pos;
            this.station = station;
            level = player.level();
            SimpleContainer decor = new SimpleContainer(27);
            for (int i = 0; i < 27; i++) {
                int col = i % 9;
                if (PREP.containsKey(station) ? i == 11 : col >= 1 && col <= 3) {
                    addSlot(new Slot(contents, i / 9 * 3 + col - 1, 0, 0));
                } else if (i == 16) {
                    addSlot(new Slot(contents, 9, 0, 0) {
                        public boolean mayPlace(ItemStack stack) { return false; }
                    });
                } else {
                    ItemStack icon = new ItemStack(i == 14 ? Items.CAMPFIRE : Items.STAINED_GLASS_PANE.gray());
                    if (i == 14) icon.set(DataComponents.CUSTOM_NAME, Component.literal("Cook"));
                    decor.setItem(i, icon);
                    addSlot(new Slot(decor, i, 0, 0) {
                        public boolean mayPickup(Player p) { return false; }
                        public boolean mayPlace(ItemStack s) { return false; }
                    });
                }
            }
            for (int i = 0; i < 36; i++) addSlot(new Slot(player.getInventory(), (i + 9) % 36, 0, 0));
        }

        public boolean stillValid(Player player) {
            return player.level() == level && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64 && Addons.isEnabled("cultivation")
                    && ("CLT_COUNTER_" + station).equals(SlimefunBlocks.idAt(level, pos));
        }

        public ItemStack quickMoveStack(Player p, int slot) { return ItemStack.EMPTY; }

        public void clicked(int slot, int button, ContainerInput input, Player p) {
            if (slot == 14 && p instanceof ServerPlayer sp && stillValid(p)) {
                cook(sp, pos, station, contents, contents, 9);
                sendAllDataToRemote();
            } else super.clicked(slot, button, input, p);
        }

        public void removed(Player p) {
            super.removed(p);
            clearContainer(p, contents);
        }
    }
}
