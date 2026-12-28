package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * LiteXpansion UU Crafter upstream-exact: 54-slot chest menu with a 3x3 uu-matter
 * template grid (slots 12-14/21-23/30-32), uu-matter input 19, output 25,
 * start/stop toggle 40. Pattern matching against upstream uumatter.yml shapes;
 * a match consumes one uu-matter per non-empty template cell from the input slot
 * and costs 50000 energy per craft (upstream UUCrafter#tick).
 */
public final class LitexUUCrafter implements net.fabricmc.api.ModInitializer {

    @Override
    public void onInitialize() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK
                .register(LitexUUCrafter::tick);
    }

    private static final int INPUT_SLOT = 19;
    private static final int OUTPUT_SLOT = 25;
    private static final int[] CRAFTING_SLOTS = {12, 13, 14, 21, 22, 23, 30, 31, 32};
    private static final int START_STOP = 40;
    private static final int ENERGY_CONSUMPTION = 50_000;

    private record UuRecipe(String item, int count, String pattern, int cells) {}

    private static final List<UuRecipe> RECIPES = new ArrayList<>();

    private static void add(String item, int count, String pattern) {
        int cells = 0;
        for (char c : pattern.toCharArray()) {
            if (c == 'x') {
                cells++;
            }
        }
        RECIPES.add(new UuRecipe(item, count, pattern, cells));
    }

    static {
        add("COAL", 20, "  xx    x");
        add("COPPER_DUST", 1, "  xx x   ");
        add("DIAMOND", 1, "xxxxxxxxx");
        add("GOLD_ORE", 2, " x xxx x ");
        add("IRON_ORE", 2, "x x x x x");
        add("LAPIS_LAZULI", 9, " x  x  x ");
        add("REDSTONE", 24, "    x xxx");
        add("TIN_DUST", 5, "   x x  x");
        add("CHISELED_STONE_BRICKS", 48, "xx xx x  ");
        add("CLAY_BALL", 48, "xx x  xx ");
        add("GLASS", 32, " x x x x ");
        add("GLOWSTONE", 8, " x x xxxx");
        add("GRASS_BLOCK", 16, "   x  x  ");
        add("MOSSY_COBBLESTONE", 16, "    x x x");
        add("MYCELIUM", 24, "   x xxxx");
        add("NETHERRACK", 16, "  x x x  ");
        add("OBSIDIAN", 12, "x xx x   ");
        add("SANDSTONE", 16, "     x x ");
        add("SNOW_BLOCK", 4, "x x      ");
        add("STONE", 16, "    x    ");
        add("OAK_LOG", 8, " x       ");
        add("WHITE_WOOL", 12, "x x    x ");
        add("BONE", 32, "x  xx x  ");
        add("CACTUS", 48, " x xxxx x");
        add("COCOA_BEANS", 32, "xx   xxx ");
        add("FEATHER", 32, " x  x x x");
        add("FLINT", 32, " x xx xx ");
        add("GUNPOWDER", 15, "xxxx  xxx");
        add("INK_SAC", 48, " xx xx x ");
        add("LAVA_BUCKET", 1, "  x x  x ");
        add("WATER_BUCKET", 1, "    x  x ");
        add("SNOWBALL", 16, "      xxx");
        add("SUGAR_CANE", 48, "x xx xx x");
        add("VINE", 24, "x  x  x  ");
        add("STICKY_RESIN", 1, "x x   x x");
    }

    public LitexUUCrafter() {}

    // ---------------- container ----------------

    private static final class UuContainer extends net.minecraft.world.SimpleContainer {
        private final SlimefunStorage st;
        private final String key;

        UuContainer(SlimefunStorage st, String key) {
            super(54);
            this.st = st;
            this.key = key;
            net.minecraft.nbt.CompoundTag state = st.machineState(key);
            net.minecraft.nbt.ListTag menu = state.getListOrEmpty("uumenu");
            for (int i = 0; i < 54 && i < menu.size(); i++) {
                net.minecraft.nbt.CompoundTag tag = menu.getCompoundOrEmpty(i);
                if (!tag.isEmpty()) {
                    super.setItem(i, com.slimefun.fabric.electric.Electric.decodeStack(tag));
                }
            }
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            super.setItem(slot, stack);
            persist(slot, stack);
        }

        private void persist(int slot, ItemStack stack) {
            net.minecraft.nbt.CompoundTag state = st.machineState(key);
            net.minecraft.nbt.ListTag menu = state.getListOrEmpty("uumenu");
            while (menu.size() < 54) {
                menu.add(new net.minecraft.nbt.CompoundTag());
            }
            menu.set(slot, stack.isEmpty()
                    ? new net.minecraft.nbt.CompoundTag()
                    : com.slimefun.fabric.electric.Electric.encodeStack(stack));
            state.put("uumenu", menu);
            st.touchMachines();
        }
    }

    public static void open(ServerPlayer player, Level level, BlockPos pos) {
        String key = level.dimension().identifier().toString() + ";"
                + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        UuContainer container = new UuContainer(storage, key);
        paintToggle(container, storage, key);
        player.openMenu(new net.minecraft.world.SimpleMenuProvider((containerId, inventory, p) ->
                new net.minecraft.world.inventory.ChestMenu(
                        net.minecraft.world.inventory.MenuType.GENERIC_9x6, containerId, inventory, container, 6) {
                    @Override
                    public void clicked(int slotId, int button, net.minecraft.world.inventory.ContainerInput type,
                            net.minecraft.world.entity.player.Player clicker) {
                        if (slotId == START_STOP) {
                            net.minecraft.nbt.CompoundTag state = storage.machineState(key);
                            boolean running = !state.getBooleanOr("uurunning", false);
                            state.putBoolean("uurunning", running);
                            storage.touchMachines();
                            paintToggle(container, storage, key);
                            return;
                        }
                        if (slotId >= 0 && slotId < 54 && slotId != INPUT_SLOT && slotId != OUTPUT_SLOT
                                && !isCraftingSlot(slotId)) {
                            return; // background inert
                        }
                        super.clicked(slotId, button, type, clicker);
                        // template slots accept uu-matter only, single item each
                        for (int cs : CRAFTING_SLOTS) {
                            ItemStack s = container.getItem(cs);
                            if (!s.isEmpty()) {
                                if (!"UU_MATTER".equals(SlimefunItems.idOf(s))) {
                                    eject(clicker, container, cs);
                                } else if (s.getCount() > 1) {
                                    // template cells are markers — keep one, refund the rest
                                    ItemStack extra = s.copy();
                                    extra.setCount(s.getCount() - 1);
                                    s.setCount(1);
                                    container.setItem(cs, s);
                                    if (!clicker.getInventory().add(extra)) {
                                        clicker.drop(extra, false, net.minecraft.util.Prediction.SERVER_ONLY);
                                    }
                                }
                            }
                        }
                        // input slot accepts uu-matter only
                        ItemStack in = container.getItem(INPUT_SLOT);
                        if (!in.isEmpty() && !"UU_MATTER".equals(SlimefunItems.idOf(in))) {
                            eject(clicker, container, INPUT_SLOT);
                        }
                    }

                    private void eject(net.minecraft.world.entity.player.Player clicker,
                            UuContainer container, int slot) {
                        ItemStack s = container.getItem(slot).copy();
                        container.setItem(slot, ItemStack.EMPTY);
                        if (!clicker.getInventory().add(s)) {
                            clicker.drop(s, false, net.minecraft.util.Prediction.SERVER_ONLY);
                        }
                    }

                    @Override
                    public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int index) {
                        net.minecraft.world.inventory.Slot slot = getSlot(index);
                        if (!slot.hasItem()) {
                            return ItemStack.EMPTY;
                        }
                        ItemStack stack = slot.getItem();
                        ItemStack copy = stack.copy();
                        if (index >= 54) {
                            if (!"UU_MATTER".equals(SlimefunItems.idOf(stack))) {
                                return ItemStack.EMPTY;
                            }
                            if (!moveItemStackTo(stack, INPUT_SLOT, INPUT_SLOT + 1, false)) {
                                return ItemStack.EMPTY;
                            }
                        } else {
                            if (!moveItemStackTo(stack, 54, slots.size(), true)) {
                                return ItemStack.EMPTY;
                            }
                        }
                        if (stack.isEmpty()) {
                            slot.setByPlayer(ItemStack.EMPTY);
                        } else {
                            slot.setChanged();
                        }
                        return copy;
                    }
                }, com.slimefun.fabric.ComputerGui.windowTitle("UU Crafter", "crafter")));
    }

    private static boolean isCraftingSlot(int slot) {
        for (int cs : CRAFTING_SLOTS) {
            if (cs == slot) {
                return true;
            }
        }
        return false;
    }

    private static void paintToggle(UuContainer container, SlimefunStorage storage, String key) {
        boolean running = storage.machineState(key).getBooleanOr("uurunning", false);
        ItemStack pane = new ItemStack(running
                ? Items.STAINED_GLASS_PANE.lime() : Items.STAINED_GLASS_PANE.red());
        pane.set(DataComponents.CUSTOM_NAME,
                Component.literal(running ? "Click to stop" : "Click to start"));
        container.setItem(START_STOP, pane);
    }

    // ---------------- crafting runtime ----------------

    /** One craft attempt, upstream UUCrafter#tick: template occupancy pattern is
     *  matched against the uumatter.yml shapes; on a match one uu-matter per
     *  non-empty template cell is consumed from the input slot, the output is
     *  pushed when it fits, and 50000 energy is drawn from the network.
     *  Package-visible for behavioral tests. */
    static boolean tickCraft(SlimefunStorage storage, Map<String, String> blocks,
            net.minecraft.server.level.ServerLevel level, String key) {
        net.minecraft.nbt.CompoundTag state = storage.machineState(key);
        if (!state.getBooleanOr("uurunning", false)) {
            return false;
        }
        net.minecraft.nbt.ListTag menu = state.getListOrEmpty("uumenu");
        if (menu.size() < 54) {
            return false;
        }
        // occupancy pattern across the 3x3 template grid
        StringBuilder pattern = new StringBuilder();
        for (int cs : CRAFTING_SLOTS) {
            net.minecraft.nbt.CompoundTag tag = menu.getCompoundOrEmpty(cs);
            boolean filled = false;
            if (!tag.isEmpty()) {
                ItemStack s = com.slimefun.fabric.electric.Electric.decodeStack(tag);
                filled = !s.isEmpty() && "UU_MATTER".equals(SlimefunItems.idOf(s));
            }
            pattern.append(filled ? 'x' : ' ');
        }
        for (UuRecipe recipe : RECIPES) {
            if (!recipe.pattern().equals(pattern.toString())) {
                continue;
            }
            // input must hold at least `cells` uu-matter
            net.minecraft.nbt.CompoundTag inTag = menu.getCompoundOrEmpty(INPUT_SLOT);
            if (inTag.isEmpty()) {
                return false;
            }
            ItemStack input = com.slimefun.fabric.electric.Electric.decodeStack(inTag);
            if (!"UU_MATTER".equals(SlimefunItems.idOf(input)) || input.getCount() < recipe.cells()) {
                return false;
            }
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getValue(net.minecraft.resources.Identifier.withDefaultNamespace(recipe.item().toLowerCase()));
            ItemStack output;
            if (item != null && item != Items.AIR) {
                output = new ItemStack(item, recipe.count());
            } else {
                output = SlimefunItems.stack(recipe.item());
                output.setCount(recipe.count());
            }
            if (output.isEmpty()) {
                return false;
            }
            // output fits check: empty or mergeable
            net.minecraft.nbt.CompoundTag outTag = menu.getCompoundOrEmpty(OUTPUT_SLOT);
            ItemStack existing = outTag.isEmpty()
                    ? ItemStack.EMPTY
                    : com.slimefun.fabric.electric.Electric.decodeStack(outTag);
            if (!existing.isEmpty()
                    && (!ItemStack.isSameItemSameComponents(existing, output)
                            || existing.getCount() + output.getCount() > existing.getMaxStackSize())) {
                return false;
            }
            // upstream: the machine has a local 50000 buffer filled from the
            // network like any consumer; each craft removes 50000 from it
            long charge = storage.charge(key);
            if (charge < ENERGY_CONSUMPTION) {
                return false;
            }
            storage.setCharge(key, charge - ENERGY_CONSUMPTION);
            input.shrink(recipe.cells());
            menu.set(INPUT_SLOT, input.isEmpty()
                    ? new net.minecraft.nbt.CompoundTag()
                    : com.slimefun.fabric.electric.Electric.encodeStack(input));
            if (existing.isEmpty()) {
                menu.set(OUTPUT_SLOT, com.slimefun.fabric.electric.Electric.encodeStack(output));
            } else {
                existing.grow(output.getCount());
                menu.set(OUTPUT_SLOT, com.slimefun.fabric.electric.Electric.encodeStack(existing));
            }
            state.put("uumenu", menu);
            storage.touchMachines();
            return true;
        }
        return false;
    }

    /** Per-slimefun-tick driver registered from the mod init. */
    public static void tick(net.minecraft.server.MinecraftServer server) {
        if (server.getTickCount() % com.slimefun.fabric.electric.Electric.TICK_INTERVAL != 0) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        for (String key : storage.keysWithId("UU_CRAFTER")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
            String[] parts = key.split(";", 4);
            if (parts.length != 4) {
                continue;
            }
            try {
                var dim = net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.DIMENSION,
                        net.minecraft.resources.Identifier.parse(parts[0]));
                net.minecraft.server.level.ServerLevel level = server.getLevel(dim);
                if (level == null) {
                    continue;
                }
                BlockPos pos = new BlockPos(Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                if (!level.hasChunkAt(pos)) {
                    continue;
                }
                tickCraft(storage, blocks, level, key);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }
}
