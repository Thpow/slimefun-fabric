package com.slimefun.fabric;

import com.google.gson.JsonObject;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** AssemblyTable.TYPE uses all six rows of a double chest; the guide grids are thumbnails. */
public final class GalactifunAssembly extends AbstractContainerMenu {
    static final String TABLE = "GF_ASSEMBLY_TABLE";
    private static final int BOOK = 7, CRAFT = 16, OUTPUT = 43;
    // ItemStacks cannot be class-init constants: the item registry is not
    // bound yet when the class first loads during plugin entrypoints.
    private static ItemStack bookButton() {
        return button(new ItemStack(Items.BOOK), "Recipes: click to cycle, right-click to return");
    }

    private static ItemStack craftButton() {
        return button(new ItemStack(Items.CRAFTING_TABLE), "Assemble / exit preview");
    }
    private final AssemblyContainer contents;
    private final String key;
    private final List<Pattern> recipes;
    private int preview = -1;

    record Pattern(String id, Ingredient[] cells) {}

    static List<Pattern> parse(JsonObject data) {
        var symbols = new HashMap<Character, Ingredient>();
        for (var e : data.getAsJsonObject("key").entrySet()) {
            String symbol = e.getKey(), id = e.getValue().getAsString();
            if (symbol.length() != 1 || symbol.equals(".")) throw new IllegalArgumentException(symbol);
            Ingredient ingredient;
            if (id.startsWith("minecraft:")) {
                var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
                if (item == null || item == Items.AIR) throw new IllegalArgumentException(id);
                ingredient = Ingredient.of(item, 1);
            } else {
                if (!SlimefunData.items.has(id)) throw new IllegalArgumentException(id);
                ingredient = Ingredient.sf(id, 1);
            }
            symbols.put(symbol.charAt(0), ingredient);
        }
        List<Pattern> result = new ArrayList<>();
        for (var e : data.getAsJsonObject("patterns").entrySet()) {
            String id = e.getKey();
            var rows = e.getValue().getAsJsonArray();
            if (!SlimefunData.items.has(id) || rows.size() != 6) throw new IllegalArgumentException(id);
            Ingredient[] cells = new Ingredient[36];
            boolean occupied = false;
            for (int row = 0; row < 6; row++) {
                String line = rows.get(row).getAsString();
                if (line.length() != 6) throw new IllegalArgumentException(id + ": " + line);
                for (int col = 0; col < 6; col++) {
                    char symbol = line.charAt(col);
                    if (symbol == '.') continue;
                    if (!symbols.containsKey(symbol)) throw new IllegalArgumentException(id + ": " + symbol);
                    cells[row * 6 + col] = symbols.get(symbol);
                    occupied = true;
                }
            }
            if (!occupied) throw new IllegalArgumentException(id);
            result.add(new Pattern(id, cells));
        }
        if (result.isEmpty()) throw new IllegalArgumentException("no patterns");
        return result;
    }

    public static void open(Player player, String key, String title) {
        player.openMenu(new SimpleMenuProvider((sync, inv, p) -> new GalactifunAssembly(sync, inv, key),
                com.slimefun.fabric.ComputerGui.windowTitle(title, "crafter")));
    }

    GalactifunAssembly(int sync, Inventory inv, String key) {
        super(MenuType.GENERIC_9x6, sync);
        this.key = key;
        recipes = parse(SlimefunData.items.getAsJsonObject(TABLE).getAsJsonObject("assembly6"));
        contents = new AssemblyContainer(SlimefunStorage.get(inv.player.level().getServer()), key);
        for (int i = 0; i < 54; i++) {
            final int index = i;
            addSlot(new Slot(contents, i, 0, 0) {
                @Override public boolean mayPlace(ItemStack stack) { return preview < 0 && index % 9 < 6; }
                @Override public boolean mayPickup(Player player) {
                    return preview < 0 && (index % 9 < 6 || index == OUTPUT);
                }
                @Override public ItemStack getItem() {
                    if (preview >= 0) {
                        Pattern pattern = recipes.get(preview);
                        if (index == OUTPUT) return SlimefunItems.stack(pattern.id());
                        if (index % 9 < 6) {
                            Ingredient cell = pattern.cells()[index / 9 * 6 + index % 9];
                            return cell == null ? ItemStack.EMPTY : cell.stack();
                        }
                    }
                    return super.getItem();
                }
            });
        }
        for (int i = 0; i < 36; i++) addSlot(new Slot(inv, (i + 9) % 36, 0, 0));
    }

    private static ItemStack button(ItemStack stack, String label) {
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(label));
        return stack;
    }

    @Override public boolean stillValid(Player player) {
        BlockPos pos = Electric.blockPos(key);
        return key.equals(Electric.posKey(player.level().dimension().identifier().toString(), pos))
                && pos.closerToCenterThan(player.position(), 8) && TABLE.equals(SlimefunBlocks.idAt(player.level(), pos))
                && !SlimefunItems.disabledFor(player.level().getServer(), TABLE) && Researches.isUnlocked(player, TABLE);
    }

    @Override public void clicked(int slot, int button, ContainerInput type, Player player) {
        if (!stillValid(player)) return;
        if (slot == BOOK) preview = button == 1 ? -1 : (preview + 1) % recipes.size();
        else if (slot == CRAFT) {
            if (preview < 0 && player instanceof ServerPlayer sp) craft(sp);
            preview = -1;
        } else if (preview < 0) super.clicked(slot, button, type, player);
        else sendAllDataToRemote();
    }

    private void craft(ServerPlayer player) {
        var storage = SlimefunStorage.get(player.level().getServer());
        long cost = Electric.machine(TABLE).energy();
        if (storage.charge(key) < cost) {
            player.sendSystemMessage(Component.literal("Assembly requires " + cost + " J"));
            return;
        }
        next: for (Pattern pattern : recipes) {
            for (int i = 0; i < 36; i++) {
                ItemStack stack = contents.getItem(i / 6 * 9 + i % 6);
                Ingredient cell = pattern.cells()[i];
                if (cell == null) {
                    if (!stack.isEmpty()) continue next;
                } else {
                    if (stack.isEmpty() || !cell.matchesIgnoreCount(stack)) {
                        continue next;
                    }
                }
            }
            if (!Researches.isUnlocked(player, pattern.id())) {
                player.sendSystemMessage(Component.literal(
                        "You don't have the required research to assemble " + pattern.id() + "."));
                return;
            }
            ItemStack result = SlimefunItems.stack(pattern.id());
            ItemStack existing = contents.getItem(OUTPUT);
            if (existing.isEmpty()) {
                contents.setItem(OUTPUT, result);
            } else if (ItemStack.isSameItemSameComponents(existing, result)
                    && existing.getCount() + result.getCount() <= existing.getMaxStackSize()) {
                ItemStack merged = existing.copy();
                merged.grow(result.getCount());
                contents.setItem(OUTPUT, merged);
            } else {
                player.sendSystemMessage(Component.literal("Not enough room in the assembly output."));
                return;
            }
            for (int i = 0; i < 36; i++) contents.removeItem(i / 6 * 9 + i % 6, 1);
            storage.setCharge(key, 0);
            return;
        }
        player.sendSystemMessage(Component.literal("Invalid assembly recipe."));
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (preview >= 0 || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = getSlot(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (index < 54) {
            if (!slot.mayPickup(player) || !moveItemStackTo(stack, 54, 90, true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, 54, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }

    @Override public void removed(Player player) {
        contents.setChanged();
        super.removed(player);
    }

    private static final class AssemblyContainer extends SimpleContainer {
        private final SlimefunStorage storage;
        private final String key;
        private final ItemStack[] items = new ItemStack[54];
        private String fingerprint = "";
        private boolean loading;

        AssemblyContainer(SlimefunStorage storage, String key) {
            super(54);
            this.storage = storage;
            this.key = key;
            for (int i = 0; i < items.length; i++) items[i] = ItemStack.EMPTY;
            migrateLegacyLayout();
        }

        private static int inputIndex(int menuSlot) {
            int row = menuSlot / 9;
            int column = menuSlot % 9;
            return row < 6 && column < 6 ? row * 6 + column : -1;
        }

        private void migrateLegacyLayout() {
            var state = storage.machineState(key);
            ListTag legacy = state.getListOrEmpty("assembly");
            if (legacy.isEmpty()) return;
            for (int menuSlot = 0; menuSlot < 54; menuSlot++) {
                ItemStack stack = menuSlot < legacy.size()
                        ? Electric.decodeStack(legacy.getCompoundOrEmpty(menuSlot)) : ItemStack.EMPTY;
                if (stack.isEmpty()) continue;
                int input = inputIndex(menuSlot);
                if (input >= 0) writeStored("in", input, stack);
                else if (menuSlot == OUTPUT) writeStored("out", 0, stack);
            }
            state.remove("assembly");
            storage.touchMachines();
        }

        private String storedFingerprint() {
            var state = storage.machineState(key);
            return state.getListOrEmpty("in") + "\n" + state.getListOrEmpty("out");
        }

        private ItemStack readStored(String section, int index) {
            ListTag list = storage.machineState(key).getListOrEmpty(section);
            return index < list.size() ? Electric.decodeStack(list.getCompoundOrEmpty(index)) : ItemStack.EMPTY;
        }

        private void writeStored(String section, int index, ItemStack stack) {
            var state = storage.machineState(key);
            ListTag list = state.getListOrEmpty(section);
            Electric.writeSlot(list, index, stack);
            state.put(section, list);
        }

        private void sync() {
            String current = storedFingerprint();
            if (current.equals(fingerprint)) return;
            loading = true;
            for (int menuSlot = 0; menuSlot < 54; menuSlot++) {
                int input = inputIndex(menuSlot);
                if (input >= 0) items[menuSlot] = readStored("in", input);
                else if (menuSlot == OUTPUT) items[menuSlot] = readStored("out", 0);
                else items[menuSlot] = ItemStack.EMPTY;
            }
            loading = false;
            fingerprint = current;
        }

        private void save() {
            for (int menuSlot = 0; menuSlot < 54; menuSlot++) {
                int input = inputIndex(menuSlot);
                if (input >= 0) writeStored("in", input, items[menuSlot]);
            }
            writeStored("out", 0, items[OUTPUT]);
            fingerprint = storedFingerprint();
            storage.touchMachines();
        }

        @Override public ItemStack getItem(int slot) {
            if (slot == BOOK) return bookButton().copy();
            if (slot == CRAFT) return craftButton().copy();
            sync();
            return items[slot];
        }

        @Override public void setItem(int slot, ItemStack stack) {
            if (slot == BOOK || slot == CRAFT) return;
            sync();
            items[slot] = stack;
            save();
        }

        @Override public ItemStack removeItem(int slot, int amount) {
            if (slot == BOOK || slot == CRAFT) return ItemStack.EMPTY;
            sync();
            ItemStack removed = items[slot].split(amount);
            if (items[slot].isEmpty()) items[slot] = ItemStack.EMPTY;
            save();
            return removed;
        }

        @Override public ItemStack removeItemNoUpdate(int slot) {
            if (slot == BOOK || slot == CRAFT) return ItemStack.EMPTY;
            sync();
            ItemStack current = items[slot];
            items[slot] = ItemStack.EMPTY;
            save();
            return current;
        }

        @Override public void clearContent() {
            for (int i = 0; i < items.length; i++) items[i] = ItemStack.EMPTY;
            save();
        }

        @Override public void setChanged() {
            super.setChanged();
            if (loading) return;
            // Cargo can write the backing machine inventory while this menu is
            // open. User interactions resynchronize before mutating, so a changed
            // backing fingerprint here means the cached view is stale; refreshing
            // it must take precedence over flushing stale slots on close.
            if (!storedFingerprint().equals(fingerprint)) {
                fingerprint = "";
                sync();
            } else {
                save();
            }
        }
    }
}
