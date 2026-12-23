package com.slimefun.fabric;

import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * FluffyMachines Smart Factory. Sneak-right-click with one of the upstream
 * accepted Slimefun resources keys the factory; it recursively reduces that
 * resource's recipe to dusts/vanilla raw materials, supports the magma-block
 * alternatives for electro magnets, electric motors and heating coils, keeps
 * one non-coal template item in each input stack, and crafts one output after
 * ten powered Slimefun ticks at 1024 J per tick.
 */
final class FluffyMachinesSmartFactory {

    private static final int ENERGY = 1024;
    private static final int PROCESS_TICKS = 10;
    private static final int[] INPUT_MENU_SLOTS = {10, 11, 12, 19, 20, 21, 28, 29, 30, 37, 38, 39};
    private static final int[] OUTPUT_MENU_SLOTS = {24, 25};
    private static final int PROGRESS_SLOT = 42;
    private static final int RECIPE_SLOT = 43;

    private static final List<String> ACCEPTED = List.of(
            "BILLON_INGOT", "SOLDER_INGOT", "NICKEL_INGOT", "COBALT_INGOT",
            "DURALUMIN_INGOT", "BRONZE_INGOT", "BRASS_INGOT", "ALUMINUM_BRASS_INGOT",
            "STEEL_INGOT", "DAMASCUS_STEEL_INGOT", "ALUMINUM_BRONZE_INGOT",
            "CORINTHIAN_BRONZE_INGOT", "GILDED_IRON", "REDSTONE_ALLOY",
            "HARDENED_METAL_INGOT", "REINFORCED_ALLOY_INGOT", "FERROSILICON",
            "ELECTRO_MAGNET", "ELECTRIC_MOTOR", "HEATING_COIL", "SYNTHETIC_EMERALD",
            "GOLD_4K", "GOLD_6K", "GOLD_8K", "GOLD_10K", "GOLD_12K", "GOLD_14K",
            "GOLD_16K", "GOLD_18K", "GOLD_20K", "GOLD_22K", "GOLD_24K");
    private static final Set<String> MAGMA_ALTERNATIVES = Set.of(
            "ELECTRO_MAGNET", "ELECTRIC_MOTOR", "HEATING_COIL");
    private static final Map<String, List<List<Ingredient>>> RECIPE_CACHE = new HashMap<>();

    private FluffyMachinesSmartFactory() {}

    // ---------------- interaction and menu ----------------

    static boolean use(ServerPlayer player, ServerLevel level, net.minecraft.core.BlockPos pos) {
        if (!Addons.isEnabled("fluffymachines")
                || SlimefunItems.disabledFor(level.getServer(), "SMART_FACTORY")
                || !Researches.isUnlocked(player, "SMART_FACTORY")) {
            return false;
        }
        String key = key(level, pos);
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        if (player.isShiftKeyDown()) {
            String held = SlimefunItems.idOf(player.getMainHandItem());
            if (held == null) {
                player.sendSystemMessage(Component.literal("You can not use vanilla items with this machine!"));
            } else if (ACCEPTED.contains(held)) {
                storage.machineState(key).putString("recipe", held);
                storage.machineState(key).putInt("sf_progress", 0);
                storage.touchMachines();
                player.sendSystemMessage(Component.literal("Target recipe set to " + held));
            } else {
                player.sendSystemMessage(Component.literal("This item is not supported!"));
            }
            return true;
        }
        player.openMenu(new SimpleMenuProvider(
                (sync, inv, user) -> new FactoryMenu(sync, inv, key, player),
                Component.literal("Smart Factory")));
        return true;
    }

    private static final class FactoryMenu extends AbstractContainerMenu {
        private FactoryMenu(int sync, Inventory playerInventory, String key, Player player) {
            super(MenuType.GENERIC_9x6, sync);
            FactoryContainer container = new FactoryContainer(key, player);
            for (int i = 0; i < 54; i++) {
                if (inputIndex(i) >= 0) {
                    addSlot(new Slot(container, i, 0, 0));
                } else if (outputIndex(i) >= 0) {
                    addSlot(new OutputSlot(container, i, 0, 0));
                } else {
                    addSlot(new DecoSlot(container, i, 0, 0));
                }
            }
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(playerInventory, col + row * 9 + 9, 0, 0));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col, 0, 0));
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY; // config-style GUI: no shift-click routing upstream
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    private static final class DecoSlot extends Slot {
        DecoSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override public boolean mayPickup(Player player) { return false; }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
    }

    private static final class OutputSlot extends Slot {
        OutputSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override public boolean mayPlace(ItemStack stack) { return false; }
    }

    private static final class FactoryContainer implements Container {
        private final String key;
        private final SlimefunStorage storage;
        private final SimpleContainer deco = new SimpleContainer(1);

        private FactoryContainer(String key, Player player) {
            this.key = key;
            this.storage = SlimefunStorage.get(player.level().getServer());
            deco.setItem(0, new ItemStack(Items.STAINED_GLASS_PANE.gray()));
        }

        private CompoundTag state() {
            return storage.machineState(key);
        }

        @Override public int getContainerSize() { return 54; }
        @Override public boolean isEmpty() { return false; }

        @Override
        public ItemStack getItem(int slot) {
            int in = inputIndex(slot);
            if (in >= 0) {
                return input(state().getListOrEmpty("in"), in);
            }
            int out = outputIndex(slot);
            if (out >= 0) {
                ListTag outs = state().getListOrEmpty("out");
                return out < outs.size() ? Electric.decodeStack(outs.getCompoundOrEmpty(out)) : ItemStack.EMPTY;
            }
            if (slot == RECIPE_SLOT) {
                return recipeDisplay(state().getStringOr("recipe", ""));
            }
            if (slot == PROGRESS_SLOT) {
                ItemStack progress = new ItemStack(Items.FLINT_AND_STEEL);
                progress.set(DataComponents.CUSTOM_NAME, Component.literal("Progress: "
                        + state().getIntOr("sf_progress", 0) + "/" + PROCESS_TICKS));
                return progress;
            }
            if (slot == 9) {
                return named(new ItemStack(Items.STAINED_GLASS_PANE.black()), "Coal Slots");
            }
            if (slot == 18) {
                return named(new ItemStack(Items.STAINED_GLASS_PANE.yellow()), "Misc Slots");
            }
            return deco.getItem(0);
        }

        private static ItemStack named(ItemStack stack, String name) {
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            return stack;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack current = getItem(slot);
            if (current.isEmpty() || (inputIndex(slot) < 0 && outputIndex(slot) < 0)) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = current.split(amount);
            setItem(slot, current);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = getItem(slot);
            if (inputIndex(slot) >= 0 || outputIndex(slot) >= 0) {
                setItem(slot, ItemStack.EMPTY);
            }
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            int in = inputIndex(slot);
            if (in >= 0) {
                writeInput(state(), in, stack);
                storage.touchMachines();
                return;
            }
            int out = outputIndex(slot);
            if (out >= 0) {
                writeOutput(state(), out, stack);
                storage.touchMachines();
            }
        }

        @Override public void setChanged() { storage.touchMachines(); }
        @Override public boolean stillValid(Player player) { return true; }
        @Override public void clearContent() {}
    }

    private static int inputIndex(int menuSlot) {
        for (int i = 0; i < INPUT_MENU_SLOTS.length; i++) {
            if (INPUT_MENU_SLOTS[i] == menuSlot) {
                return i;
            }
        }
        return -1;
    }

    private static int outputIndex(int menuSlot) {
        for (int i = 0; i < OUTPUT_MENU_SLOTS.length; i++) {
            if (OUTPUT_MENU_SLOTS[i] == menuSlot) {
                return i;
            }
        }
        return -1;
    }

    private static ItemStack recipeDisplay(String recipe) {
        if (!ACCEPTED.contains(recipe)) {
            ItemStack barrier = new ItemStack(Items.BARRIER);
            barrier.set(DataComponents.CUSTOM_NAME, Component.literal("Recipe"));
            barrier.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal("Sneak and Right Click the factory with a supported resource"))));
            return barrier;
        }
        ItemStack display = SlimefunItems.stack(recipe);
        List<Component> lore = new ArrayList<>(display.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        for (Ingredient ingredient : variations(recipe).get(0)) {
            lore.add(Component.literal(ingredient.count() + "x ").append(ingredient.display()));
        }
        if (variations(recipe).size() > 1) {
            lore.add(Component.literal("This recipe has a Magma Block alternative"));
        }
        lore.add(Component.literal("Sneak and Right Click with a compatible resource to change the recipe"));
        display.set(DataComponents.LORE, new ItemLore(lore));
        return display;
    }

    // ---------------- ticking ----------------

    static void tick(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        for (Map.Entry<String, String> entry : blocks.entrySet()) {
            if (!"SMART_FACTORY".equals(entry.getValue()) || !Addons.isEnabled("fluffymachines")
                    || SlimefunItems.disabledFor(server, "SMART_FACTORY")
                    || com.slimefun.fabric.SlimefunCommands.tickSkipped(entry.getKey())) {
                continue;
            }
            ServerLevel level = levelFor(server, entry.getKey());
            if (level == null || !level.isLoaded(Electric.blockPos(entry.getKey()))) {
                continue;
            }
            tickFactory(storage, blocks, entry.getKey());
        }
    }

    private static void tickFactory(SlimefunStorage storage, Map<String, String> blocks, String key) {
        CompoundTag state = storage.machineState(key);
        String recipe = state.getStringOr("recipe", "");
        Map<Integer, Integer> ingredients = ingredientSlots(state, recipe);
        if (ingredients == null || !canOutput(state, SlimefunItems.stack(recipe))) {
            state.putInt("sf_progress", 0);
            return;
        }

        int progress = state.getIntOr("sf_progress", 0);
        if (progress < PROCESS_TICKS) {
            if (!consumeEnergy(storage, blocks, key, ENERGY)) {
                return;
            }
            state.putInt("sf_progress", progress + 1);
            storage.touchMachines();
            return;
        }

        if (!pushOutput(state, SlimefunItems.stack(recipe))) {
            state.putInt("sf_progress", 0);
            return;
        }
        ListTag in = state.getListOrEmpty("in");
        for (Map.Entry<Integer, Integer> ingredient : ingredients.entrySet()) {
            int slot = ingredient.getKey();
            ItemStack stack = input(in, slot);
            stack.shrink(ingredient.getValue());
            writeInput(state, slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
        }
        state.putInt("sf_progress", 0);
        storage.touchMachines();
    }

    /** Slot->amount map for the first recipe variation whose inputs are present. */
    private static Map<Integer, Integer> ingredientSlots(CompoundTag state, String recipe) {
        if (!ACCEPTED.contains(recipe)) {
            return null;
        }
        ListTag in = state.getListOrEmpty("in");
        for (List<Ingredient> variation : variations(recipe)) {
            Map<Integer, Integer> slots = new LinkedHashMap<>();
            boolean valid = true;
            for (Ingredient needed : variation) {
                boolean found = false;
                for (int slot = 0; slot < INPUT_MENU_SLOTS.length; slot++) {
                    if (slots.containsKey(slot)) {
                        continue;
                    }
                    ItemStack stack = input(in, slot);
                    if (stack.isEmpty() || !needed.matchesIgnoreCount(stack)) {
                        continue;
                    }
                    boolean coal = stack.is(Items.COAL);
                    int required = needed.count() + (coal ? 0 : 1);
                    if (stack.getCount() < required) {
                        continue;
                    }
                    slots.put(slot, needed.count());
                    found = true;
                    break;
                }
                if (!found) {
                    valid = false;
                    break;
                }
            }
            if (valid) {
                return slots;
            }
        }
        return null;
    }

    // ---------------- upstream recursive raw-recipe reduction ----------------

    private static List<List<Ingredient>> variations(String recipe) {
        return RECIPE_CACHE.computeIfAbsent(recipe, FluffyMachinesSmartFactory::computeVariations);
    }

    private static List<List<Ingredient>> computeVariations(String recipe) {
        Map<Ingredient, Integer> merged = new LinkedHashMap<>();
        reduceInto(recipe, merged, new HashSet<>());
        List<Ingredient> base = new ArrayList<>();
        for (Map.Entry<Ingredient, Integer> entry : merged.entrySet()) {
            base.add(new Ingredient(entry.getKey().item(), entry.getKey().sfId(), entry.getValue()));
        }
        List<List<Ingredient>> out = new ArrayList<>();
        out.add(base);
        if (MAGMA_ALTERNATIVES.contains(recipe)) {
            List<Ingredient> magma = new ArrayList<>();
            boolean changed = false;
            for (Ingredient ingredient : base) {
                if (ingredient.item() == Items.NETHERRACK && ingredient.count() % 16 == 0) {
                    magma.add(Ingredient.of(Items.MAGMA_BLOCK, ingredient.count() / 16));
                    changed = true;
                } else {
                    magma.add(ingredient);
                }
            }
            if (changed) {
                out.add(magma);
            }
        }
        return out;
    }

    private static void reduceInto(String sfId, Map<Ingredient, Integer> out, Set<String> visiting) {
        if (!visiting.add(sfId)) {
            merge(out, Ingredient.sf(sfId, 1));
            return;
        }
        List<Ingredient> recipe = craftingRecipe(sfId);
        if (recipe.isEmpty()) {
            // Better to require the item itself than silently craft for free.
            merge(out, Ingredient.sf(sfId, 1));
            visiting.remove(sfId);
            return;
        }
        for (Ingredient ingredient : recipe) {
            if (ingredient.sfId() == null) {
                mergeVanilla(out, ingredient);
            } else if (ingredient.sfId().endsWith("_DUST")) {
                merge(out, ingredient);
            } else {
                Map<Ingredient, Integer> reduced = new LinkedHashMap<>();
                reduceInto(ingredient.sfId(), reduced, new HashSet<>(visiting));
                for (Map.Entry<Ingredient, Integer> sub : reduced.entrySet()) {
                    merge(out, new Ingredient(sub.getKey().item(), sub.getKey().sfId(),
                            sub.getValue() * ingredient.count()));
                }
            }
        }
        visiting.remove(sfId);
    }

    private static void mergeVanilla(Map<Ingredient, Integer> out, Ingredient ingredient) {
        if (ingredient.item() == Items.IRON_INGOT) {
            merge(out, Ingredient.sf("IRON_DUST", ingredient.count()));
        } else if (ingredient.item() == Items.QUARTZ_BLOCK) {
            merge(out, Ingredient.of(Items.QUARTZ, ingredient.count() * 4));
        } else if (ingredient.item() == Items.REDSTONE_BLOCK) {
            merge(out, Ingredient.of(Items.REDSTONE, ingredient.count() * 9));
        } else {
            merge(out, ingredient);
        }
    }

    private static void merge(Map<Ingredient, Integer> out, Ingredient ingredient) {
        for (Map.Entry<Ingredient, Integer> entry : out.entrySet()) {
            Ingredient key = entry.getKey();
            if (key.item() == ingredient.item() && java.util.Objects.equals(key.sfId(), ingredient.sfId())) {
                out.put(key, entry.getValue() + ingredient.count());
                return;
            }
        }
        out.put(ingredient, ingredient.count());
    }

    /** The item's registered crafting-grid input; copper wire is upstream's special one-dust case. */
    private static List<Ingredient> craftingRecipe(String sfId) {
        if ("COPPER_WIRE".equals(sfId)) {
            return List.of(Ingredient.sf("COPPER_DUST", 1));
        }
        for (com.google.gson.JsonElement element : SlimefunData.recipes) {
            var recipe = element.getAsJsonObject();
            if (!sfId.equals(recipe.get("out").getAsString())) {
                continue;
            }
            List<Ingredient> inputs = new ArrayList<>();
            for (com.google.gson.JsonElement slot : recipe.getAsJsonArray("grid")) {
                if (!slot.isJsonNull()) {
                    Ingredient ingredient = Ingredient.parse(slot.getAsJsonObject());
                    if (ingredient != null) {
                        inputs.add(ingredient);
                    }
                }
            }
            return inputs;
        }
        return List.of();
    }

    // ---------------- inventories and energy ----------------

    private static ItemStack input(ListTag in, int slot) {
        return slot < in.size() ? Electric.decodeStack(in.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
    }

    private static void writeInput(CompoundTag state, int slot, ItemStack stack) {
        ListTag in = state.getListOrEmpty("in");
        while (in.size() <= slot) {
            in.add(Electric.encodeStack(ItemStack.EMPTY));
        }
        in.set(slot, Electric.encodeStack(stack));
        state.put("in", in);
    }

    private static void writeOutput(CompoundTag state, int slot, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        while (out.size() <= slot) {
            out.add(Electric.encodeStack(ItemStack.EMPTY));
        }
        out.set(slot, Electric.encodeStack(stack));
        state.put("out", out);
    }

    private static boolean canOutput(CompoundTag state, ItemStack stack) {
        CompoundTag copy = state.copy();
        copy.put("out", state.getListOrEmpty("out").copy());
        return pushOutput(copy, stack);
    }

    private static boolean pushOutput(CompoundTag state, ItemStack stack) {
        ListTag outTag = state.getListOrEmpty("out");
        ItemStack[] slots = new ItemStack[OUTPUT_MENU_SLOTS.length];
        for (int i = 0; i < slots.length; i++) {
            slots[i] = i < outTag.size() ? Electric.decodeStack(outTag.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
        }
        ItemStack remaining = stack.copy();
        for (int i = 0; i < slots.length && !remaining.isEmpty(); i++) {
            if (!slots[i].isEmpty() && ItemStack.isSameItemSameComponents(slots[i], remaining)
                    && slots[i].getCount() < slots[i].getMaxStackSize()) {
                int move = Math.min(remaining.getCount(), slots[i].getMaxStackSize() - slots[i].getCount());
                slots[i].grow(move);
                remaining.shrink(move);
            }
        }
        for (int i = 0; i < slots.length && !remaining.isEmpty(); i++) {
            if (slots[i].isEmpty()) {
                int move = Math.min(remaining.getCount(), remaining.getMaxStackSize());
                slots[i] = remaining.copyWithCount(move);
                remaining.shrink(move);
            }
        }
        if (!remaining.isEmpty()) {
            return false;
        }
        ListTag written = new ListTag();
        for (ItemStack slot : slots) {
            written.add(Electric.encodeStack(slot));
        }
        state.put("out", written);
        return true;
    }

    private static boolean consumeEnergy(SlimefunStorage storage, Map<String, String> blocks,
            String key, int amount) {
        List<String> capacitors = FluffyMachinesMechanics.networkCapacitors(blocks, key);
        int pool = 0;
        for (String cap : capacitors) {
            pool += storage.charge(cap);
        }
        if (pool < amount) {
            return false;
        }
        int remaining = amount;
        for (String cap : capacitors) {
            int charge = storage.charge(cap);
            int used = Math.min(charge, remaining);
            if (used > 0) {
                storage.setCharge(cap, charge - used);
                remaining -= used;
            }
            if (remaining == 0) {
                return true;
            }
        }
        return true;
    }

    private static String key(ServerLevel level, net.minecraft.core.BlockPos pos) {
        return level.dimension().identifier().toString()
                + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.substring(0, key.indexOf(';'));
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().toString().equals(dim)) {
                return level;
            }
        }
        return null;
    }
}
