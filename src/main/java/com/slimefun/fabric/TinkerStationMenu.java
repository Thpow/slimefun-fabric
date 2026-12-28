package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Shared vanilla-client GUI for SlimeTinker's Repair Bench and Swapping Station,
 *  which share upstream's identical 3-row layout (inputs 10/12, button 14, output 16). */
public final class TinkerStationMenu extends AbstractContainerMenu {

    public static final int INPUT_A = 10;
    public static final int INPUT_B = 12;
    public static final int BUTTON = 14;
    public static final int OUTPUT_SLOT = 16;
    private static final int SIZE = 27;

    public enum Kind { REPAIR, SWAP }

    private final StationContainer container;

    private TinkerStationMenu(int syncId, Inventory playerInv, StationContainer container) {
        super(MenuType.GENERIC_9x3, syncId);
        this.container = container;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int index = col + row * 9;
                int x = 8 + col * 18;
                int y = 18 + row * 18;
                if (index == INPUT_A || index == INPUT_B) {
                    addSlot(new InputSlot(container, index, x, y));
                } else if (index == OUTPUT_SLOT) {
                    addSlot(new OutputSlot(container, index, x, y));
                } else {
                    addSlot(new DecoSlot(container, index, x, y));
                }
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 86 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 144));
        }
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput input, Player player) {
        if (slotId == BUTTON) {
            container.craft(player);
            sendAllDataToRemote();
            return;
        }
        super.clicked(slotId, button, input, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < SIZE) {
            if (!moveItemStackTo(stack, SIZE, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, INPUT_A, INPUT_B + 1, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    public static void open(Kind kind, Player player, String posKey, String title) {
        StationContainer container = new StationContainer(kind, posKey, player);
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new TinkerStationMenu(syncId, inv, container),
                com.slimefun.fabric.ComputerGui.windowTitle(title, "industrial", 3)));
    }

    public static void dropContents(net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.BlockPos pos, String posKey, Kind kind) {
        CompoundTag state = SlimefunStorage.get(level.getServer()).machineState(posKey);
        String prefix = kind == Kind.REPAIR ? "repair_" : "swap_";
        for (String key : new String[] {prefix + "a", prefix + "b", prefix + "output"}) {
            ItemStack stack = Electric.decodeStack(state.getCompoundOrEmpty(key));
            if (!stack.isEmpty()) {
                net.minecraft.world.level.block.Block.popResource(level, pos, stack);
            }
        }
    }

    // ---- Repair logic: upstream RepairBench ----

    static String repairKitMaterial(ItemStack kit) {
        String id = SlimefunItems.idOf(kit);
        if (id != null && id.startsWith("PART_REPAIR_KIT_")) {
            return id.substring("PART_REPAIR_KIT_".length());
        }
        return null;
    }

    static Result craftRepair(ItemStack item, ItemStack kit) {
        if (item.isEmpty()) {
            return error("Input a item into the first slot.");
        }
        boolean tool = TinkerProgression.isTool(item);
        boolean armour = TinkerProgression.isArmour(item);
        if (!tool && !armour) {
            return error("The item in the first slot isn't an assembled tool or armour piece.");
        }
        String kitMaterial = repairKitMaterial(kit);
        if (kitMaterial == null) {
            return error("Input a repair kit into the second slot.");
        }
        char key = tool ? 'H' : 'P';
        String itemMaterial = TinkerTools.materialFromVisibleLore(item, key);
        if (itemMaterial == null) {
            return error("The kit type does not match the item material.");
        }
        boolean matches = itemMaterial.equals(kitMaterial);
        if (!matches) {
            return error("The kit type does not match the item material.");
        }
        ItemStack output = item.copyWithCount(1);
        int maxDamage = output.getMaxDamage();
        if (maxDamage > 0) {
            int damage = output.getDamageValue();
            output.setDamageValue(Math.max(damage - maxDamage / 3, 0));
        }
        return new Result(output, 1, null);
    }

    // ---- Swap logic: upstream SwappingStation ----

    record PartInfo(String partClass, String type, String material) {}

    static PartInfo partInfo(ItemStack part) {
        TinkerTools.Part head = TinkerTools.headPart(part);
        if (head != null) {
            return new PartInfo("HEAD", head.type(), head.material());
        }
        String binding = TinkerTools.bindingMaterial(part);
        if (binding != null) {
            return new PartInfo("BINDING", null, binding);
        }
        String rod = TinkerTools.rodMaterial(part);
        if (rod != null) {
            return new PartInfo("ROD", null, rod);
        }
        TinkerTools.Part plates = TinkerTools.platePart(part);
        if (plates != null) {
            return new PartInfo("PLATES", plates.type(), plates.material());
        }
        String gambeson = TinkerTools.gambesonMaterial(part);
        if (gambeson != null) {
            return new PartInfo("GAMBESON", null, gambeson);
        }
        String links = TinkerTools.linksMaterial(part);
        if (links != null) {
            return new PartInfo("LINKS", null, links);
        }
        return null;
    }

    record Result(ItemStack item, int consumeB, String error) {}

    static Result error(String message) {
        return new Result(ItemStack.EMPTY, 0, message);
    }

    static Result craftSwap(ItemStack item, ItemStack part) {
        if (item.isEmpty()) {
            return error("Input a tool into the first slot.");
        }
        if (item.getCount() > 1) {
            return error("Nope - nerd");
        }
        if (part.isEmpty()) {
            return error("Input a replacement part into the second slot.");
        }
        PartInfo info = partInfo(part);
        boolean tool = TinkerProgression.isTool(item);
        boolean armour = TinkerProgression.isArmour(item);
        if (tool) {
            if (info == null || !(info.partClass().equals("HEAD")
                    || info.partClass().equals("BINDING") || info.partClass().equals("ROD"))) {
                return error("This part cannot be swapped onto this tool.");
            }
        } else if (armour) {
            if (info == null || !(info.partClass().equals("PLATES")
                    || info.partClass().equals("GAMBESON") || info.partClass().equals("LINKS"))) {
                return error("This part cannot be swapped onto this tool.");
            }
        } else {
            return error("The item in the first slot isn't an assembled tool or armour piece.");
        }

        // Type mismatch checks (e.g. axe head onto a pickaxe)
        if (tool && info.partClass().equals("HEAD") && info.type() != null) {
            String toolType = toolTypeOf(item);
            if (toolType == null || !info.type().equals(toolType)) {
                return error("This head type cannot be swapped onto this tool.");
            }
        }
        if (armour && info.partClass().equals("PLATES") && info.type() != null) {
            String armourType = armourTypeOf(item);
            if (armourType == null || !info.type().equals(armourType)) {
                return error("This plate type cannot be swapped onto this armour.");
            }
        }

        ItemStack output = item.copy();
        // Collect current materials, apply the swap
        char headKey = tool ? 'H' : 'P';
        char bindKey = tool ? 'B' : 'G';
        char rodKey = tool ? 'R' : 'L';
        String first = TinkerTools.materialFromVisibleLore(output, headKey);
        String second = TinkerTools.materialFromVisibleLore(output, bindKey);
        String third = TinkerTools.materialFromVisibleLore(output, rodKey);
        switch (info.partClass()) {
            case "HEAD", "PLATES" -> first = info.material();
            case "BINDING", "GAMBESON" -> second = info.material();
            case "ROD", "LINKS" -> third = info.material();
            default -> {}
        }
        if (first == null || second == null || third == null) {
            return error("The item in the first slot isn't an assembled tool or armour piece.");
        }

        // Explosiveness toggle follows upstream: determined only by the swapped part.
        if (tool) {
            String id = SlimefunItems.idOf(output);
            boolean explosivePart = isExplosivePart(info);
            if (explosivePart && !id.endsWith("_EXP")) {
                SlimefunItems.setId(output, id + "_EXP");
            } else if (!explosivePart && id.endsWith("_EXP")) {
                SlimefunItems.setId(output, id.substring(0, id.length() - 4));
            }
        }

        // Rebuild visible lore/name with the same progression + modification lines.
        TinkerProgression.Progress progress = TinkerProgression.progress(output);
        var lore = output.get(DataComponents.LORE);
        List<Component> modLines = lore != null && lore.lines().size() > 12
                ? List.copyOf(lore.lines().subList(12, lore.lines().size())) : List.of();
        String type = tool ? toolTypeOf(output) : armourTypeOf(output);
        output.set(DataComponents.CUSTOM_NAME,
                TinkerTools.assembledName(first, second, third, type));
        List<Component> base = new java.util.ArrayList<>(tool
                ? TinkerTools.toolLore(first, second, third,
                        progress.level(), progress.exp(), progress.requiredExp(), progress.modSlots())
                : TinkerTools.armourLore(first, second, third,
                        progress.level(), progress.exp(), progress.requiredExp(), progress.modSlots()));
        base.addAll(modLines);
        output.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(base));
        return new Result(output, 1, null);
    }

    private static boolean isExplosivePart(PartInfo info) {
        return switch (info.partClass()) {
            case "HEAD" -> "REINFORCED_ALLOY".equals(info.material())
                    || "INFINITY_SINGULARITY".equals(info.material())
                    || "OSMIUM".equals(info.material());
            case "ROD" -> "HARDENED_METAL".equals(info.material());
            default -> false;
        };
    }

    static String toolTypeOf(ItemStack item) {
        String id = SlimefunItems.idOf(item);
        if (id == null) {
            return null;
        }
        if (id.startsWith("TOOL_PICKAXE")) return "PICK";
        if (id.startsWith("TOOL_SHOVEL")) return "SHOVEL";
        if (id.startsWith("TOOL_AXE")) return "AXE";
        if (id.startsWith("TOOL_SWORD")) return "SWORD";
        if (id.startsWith("TOOL_HOE")) return "HOE";
        return null;
    }

    static String armourTypeOf(ItemStack item) {
        String id = SlimefunItems.idOf(item);
        if (id == null) {
            return null;
        }
        if (id.startsWith("ARMOUR_HELM")) return "HELMET";
        if (id.startsWith("ARMOUR_CHESTPLATE")) return "CHESTPLATE";
        if (id.startsWith("ARMOUR_LEGGINGS")) return "LEGGINGS";
        if (id.startsWith("ARMOUR_BOOTS")) return "BOOTS";
        return null;
    }

    // ---- slots + container ----

    private static class DecoSlot extends Slot {
        DecoSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    private static final class OutputSlot extends DecoSlot {
        OutputSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return true;
        }
    }

    private static final class InputSlot extends Slot {
        InputSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return true;
        }
    }

    private static final class StationContainer implements Container {
        private final Kind kind;
        private final String key;
        private final SlimefunStorage storage;
        private final ItemStack border;

        StationContainer(Kind kind, String key, Player player) {
            this.kind = kind;
            this.key = key;
            this.storage = SlimefunStorage.get(player.level().getServer());
            this.border = named(Items.STAINED_GLASS_PANE.black(), " ");
        }

        private CompoundTag state() {
            return storage.machineState(key);
        }

        private String keyFor(int slot) {
            String prefix = kind == Kind.REPAIR ? "repair_" : "swap_";
            return switch (slot) {
                case INPUT_A -> prefix + "a";
                case INPUT_B -> prefix + "b";
                case OUTPUT_SLOT -> prefix + "output";
                default -> null;
            };
        }

        private static ItemStack named(net.minecraft.world.item.Item item, String name) {
            ItemStack stack = new ItemStack(item);
            stack.set(DataComponents.CUSTOM_NAME,
                    Component.literal(name).setStyle(net.minecraft.network.chat.Style.EMPTY.withItalic(false)));
            return stack;
        }

        @Override
        public int getContainerSize() {
            return SIZE;
        }

        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public ItemStack getItem(int slot) {
            String key = keyFor(slot);
            if (key != null) {
                return Electric.decodeStack(state().getCompoundOrEmpty(key));
            }
            if (slot == BUTTON) {
                return named(kind == Kind.REPAIR ? Items.ANVIL : Items.PISTON,
                        kind == Kind.REPAIR ? "Repair" : "Swap Part");
            }
            return border.copy();
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack current = getItem(slot);
            if (current.isEmpty() || keyFor(slot) == null) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = current.split(amount);
            setItem(slot, current);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = getItem(slot);
            if (keyFor(slot) != null) {
                setItem(slot, ItemStack.EMPTY);
            }
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            String key = keyFor(slot);
            if (key == null) {
                return;
            }
            state().put(key, Electric.encodeStack(stack));
            storage.touchMachines();
        }

        void craft(Player player) {
            ItemStack a = getItem(INPUT_A);
            ItemStack b = getItem(INPUT_B);
            Result result = kind == Kind.REPAIR ? craftRepair(a, b) : craftSwap(a, b);
            if (result.error() != null) {
                player.sendSystemMessage(Component.literal(result.error()));
                return;
            }
            if (!getItem(OUTPUT_SLOT).isEmpty()) {
                player.sendSystemMessage(Component.literal("Clear the output slot first"));
                return;
            }
            setItem(OUTPUT_SLOT, result.item());
            ItemStack remainingA = a.copy();
            remainingA.shrink(1);
            setItem(INPUT_A, remainingA);
            ItemStack remainingB = b.copy();
            remainingB.shrink(result.consumeB());
            setItem(INPUT_B, remainingB);
        }

        @Override
        public void setChanged() {
            storage.touchMachines();
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {}
    }
}
