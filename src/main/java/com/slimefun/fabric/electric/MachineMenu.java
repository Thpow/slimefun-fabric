package com.slimefun.fabric.electric;

import com.slimefun.fabric.ComputerGui;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.SupremeMobTechMenu;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The chest-style machine GUI vanilla clients see when right-clicking a
 * Slimefun machine: border glass panes, two input slots (19/20), a progress
 * indicator (22), six output slots (24/25/33/34/42/43) and a coolant slot
 * (30, reactors). Backed by {@link SlimefunStorage} machine state.
 */
public final class MachineMenu extends AbstractContainerMenu {

    private static final int[] INPUT_SLOTS = {19, 20};
    private static final int[] OUTPUT_SLOTS = {24, 25, 33, 34, 42, 43};
    private static final Layout DEFAULT_LAYOUT = new Layout(INPUT_SLOTS, OUTPUT_SLOTS);
    private static final Layout DISSOLVER_LAYOUT = new Layout(
            new int[] {2, 3, 4, 5, 6},
            new int[] {38, 39, 40, 41, 42, 47, 48, 49, 50, 51});
    private static final Layout COMBINER_LAYOUT = new Layout(
            new int[] {10, 11, 12, 19, 20, 21}, new int[] {25});
    private static final Layout CYCLOTRON_LAYOUT = new Layout(
            new int[] {19, 20}, new int[] {24, 25});
    private static final Layout TECH_GENERATOR_LAYOUT = new Layout(
            new int[] {10, 13, 14, 15, 16}, new int[] {40, 41, 42, 43, 44, 49, 50, 51, 52, 53});
    private static final Layout TECH_ROBOTIC_LAYOUT = new Layout(new int[] {10}, new int[] {43});
    private static final Layout REFINERY_LAYOUT = new Layout(new int[] {21, 30}, new int[] {25, 34}, 23, -1, null);
    private static final int[] REFINERY_OPTIONS = {0, 9, 18, 27, 36, 45, 1, 10, 19, 28, 37, 46};
    private static final Layout RTG_LAYOUT = new Layout(
            new int[] {19, 20}, new int[] {15, 16, 17, 24, 25, 26, 33, 34, 35});
    private static final Layout FABRICATOR_LAYOUT = new Layout(
            new int[] {10, 11, 12, 19, 20, 21, 28, 29, 30},
            new int[] {15, 16, 17, 24, 25, 26, 33, 34, 35});
    private static final int PROGRESS_SLOT = 22;

    private static final Layout CHICKEN_LAYOUT = new Layout(
            new int[] {19, 20}, new int[] {24, 25}, PROGRESS_SLOT, -1, null);
    private static final Layout EXCITATION_LAYOUT = new Layout(
            new int[] {4}, new int[] {37, 38, 39, 40, 41, 42, 43}, PROGRESS_SLOT, -1, null);

    // FluffyMachines slot maps
    private static final int[] FLUFFY_GRID = {19, 20, 21, 28, 29, 30, 37, 38, 39};
    private static final Layout FLUFFY_CRAFTER_LAYOUT = new Layout(
            FLUFFY_GRID, new int[] {33, 34}, -1, -1, null);
    private static final Layout FLUFFY_TABLE_LAYOUT = new Layout(
            FLUFFY_GRID, new int[] {42, 43}, -1, -1, null);
    private static final Layout FLUFFY_SAW_LAYOUT = new Layout(
            new int[] {29}, new int[] {33, 34}, -1, -1, null);
    private static final Layout SMART_FACTORY_LAYOUT = new Layout(
            new int[] {10, 11, 12, 19, 20, 21, 28, 29, 30, 37, 38, 39}, new int[] {24, 25}, 42, -1, null);
    private static final Layout DISENCHANTER_LAYOUT = new Layout(
            new int[] {19, 25}, new int[] {31, 40}, 13, -1, null);
    private static final Layout SPRINKLER_LAYOUT = new Layout(
            new int[0], new int[0], -1, -1, null);
    private static final Layout CHARGING_LAYOUT = new Layout(
            new int[] {19, 20}, new int[] {24, 25}, PROGRESS_SLOT, -1, null);

    private static final Layout FOUNDRY_LAYOUT = new Layout(
            new int[] {10}, new int[] {13, 16}, -1, -1, null);

    private record Layout(int[] inputs, int[] outputs, int progressSlot, int extraSlot,
            String extraSection) {
        Layout(int[] inputs, int[] outputs) {
            this(inputs, outputs, PROGRESS_SLOT, COOLANT_SLOT, "cool");
        }
    }

    // FluffyMachines BackpackLoader / BackpackUnloader slot maps
    private static final Layout LOADER_LAYOUT = new Layout(
            new int[] {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25},
            new int[] {53}, -1, 45, "backpack");
    private static final Layout UNLOADER_LAYOUT = new Layout(
            new int[] {0},
            new int[] {28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43}, -1, -1, null);

    private static final Layout WIDE_INPUT_LAYOUT = new Layout(
            new int[] {10, 11, 12, 19, 20, 21}, new int[] {24, 25, 33, 34, 42, 43});
    private static final int[] BUS_SLOTS = {10, 11, 12, 19, 20, 21, 28, 29, 30};
    private static final Layout INPUT_BUS_LAYOUT = new Layout(BUS_SLOTS, new int[0]);
    private static final Layout OUTPUT_BUS_LAYOUT = new Layout(new int[0], BUS_SLOTS);
    private static final Layout ASSEMBLY_LAYOUT = new Layout(new int[36], new int[1]);

    /** Number of input slots the machine's menu layout exposes — cargo insertion
     *  uses it as the capacity bound for machine input inventories. */
    public static int inputSlotsFor(String id) {
        var kind = SupremeMobTechMenu.kindOf(id);
        return kind == null ? layoutFor(id).inputs.length : SupremeMobTechMenu.inputCount(kind);
    }

    public static int outputSlotsFor(String id) {
        var kind = SupremeMobTechMenu.kindOf(id);
        return kind == null ? layoutFor(id).outputs.length : SupremeMobTechMenu.outputCount(kind);
    }

    private static Layout layoutFor(String id) {
        if ("TechGenerator".equals(Electric.classOf(id))) return TECH_GENERATOR_LAYOUT;
        if ("TechRobotic".equals(Electric.classOf(id))) return TECH_ROBOTIC_LAYOUT;
        if ("BACKPACK_LOADER".equals(id)) return LOADER_LAYOUT;
        if ("BACKPACK_UNLOADER".equals(id)) return UNLOADER_LAYOUT;
        if (id != null) {
            switch (id) {
                case "GF_ASSEMBLY_TABLE": return ASSEMBLY_LAYOUT;
                case "AUTO_CRAFTING_TABLE": return FLUFFY_TABLE_LAYOUT;
                case "AUTO_ENHANCED_CRAFTING_TABLE", "AUTO_MAGIC_WORKBENCH", "AUTO_ARMOR_FORGE",
                        "AUTO_ANCIENT_ALTAR": return FLUFFY_CRAFTER_LAYOUT;
                case "AUTO_TABLE_SAW": return FLUFFY_SAW_LAYOUT;
                case "SMART_FACTORY": return SMART_FACTORY_LAYOUT;
                case "ADVANCED_AUTO_DISENCHANTER": return DISENCHANTER_LAYOUT;
                case "WATER_SPRINKLER": return SPRINKLER_LAYOUT;
                case "SUPERHEATED_FURNACE": return FOUNDRY_LAYOUT;
                case "ADVANCED_CHARGING_BENCH": return CHARGING_LAYOUT;
                case "HZ_INPUT_BUS": return INPUT_BUS_LAYOUT;
                case "HZ_OUTPUT_BUS": return OUTPUT_BUS_LAYOUT;
                default:
            }
        }
        if ("CHEMICAL_DISSOLVER".equals(id)) return DISSOLVER_LAYOUT;
        if ("CHEMICAL_COMBINER".equals(id)) return COMBINER_LAYOUT;
        if ("ELECTRIC_GOLD_REFINERY".equals(id)) return REFINERY_LAYOUT;
        if ("CYCLOTRON".equals(id)) return CYCLOTRON_LAYOUT;
        if ("GCE_EXCITATION_CHAMBER".equals(id) || "GCE_EXCITATION_CHAMBER_2".equals(id)
                || "GCE_EXCITATION_CHAMBER_3".equals(id)) return EXCITATION_LAYOUT;
        if ("GCE_GENETIC_SEQUENCER".equals(id) || "GCE_PRIVATE_COOP".equals(id)
                || "GCE_RESTORATION_CHAMBER".equals(id)) return CHICKEN_LAYOUT;
        if ("RTG_1".equals(id) || "RTG_2".equals(id)) return RTG_LAYOUT;
        if (id.startsWith("SUPREME_ELECTRIC_CORE") || id.startsWith("SUPREME_ELECTRIC_MAGICAL")
                || id.startsWith("SUPREME_ELECTRIC_GEAR")) return FABRICATOR_LAYOUT;
        // starvation-class fix: recipes needing more distinct inputs than the
        // default 2-slot layout holds are dead content (supreme fabricators were
        // the same bug). 3-6 distinct -> 2-row wide input; 7-9 -> the 3x3 grid.
        int distinct = Electric.maxDistinctInputs(id);
        if (distinct >= 7) return FABRICATOR_LAYOUT;
        if (distinct >= 3) return WIDE_INPUT_LAYOUT;
        return DEFAULT_LAYOUT;
    }
    private static final int COOLANT_SLOT = 30;

    /** Optional click handler for decorative "button" slots (android UI). */
    public interface ButtonHandler {
        boolean onButton(int slotId, int button, net.minecraft.world.inventory.ContainerInput type,
                net.minecraft.server.level.ServerPlayer player, String posKey);
    }

    private final ButtonHandler buttons;
    private final String posKey;
    private final Layout layout;

    private MachineMenu(int syncId, Inventory playerInv, Container machineInv) {
        this(syncId, playerInv, machineInv, null, null);
    }

    private MachineMenu(int syncId, Inventory playerInv, Container machineInv,
            String posKey, ButtonHandler buttons) {
        super(MenuType.GENERIC_9x6, syncId);
        this.posKey = posKey;
        this.buttons = buttons;
        this.layout = machineInv instanceof MachineContainer machine ? machine.layout : DEFAULT_LAYOUT;
        for (int i = 0; i < 54; i++) {
            if (isOutput(i, this.layout)) {
                addSlot(new OutputSlot(machineInv, i, 0, 0));
            } else if (isFunctional(i, this.layout)) {
                addSlot(new Slot(machineInv, i, 0, 0));
            } else {
                addSlot(new DecoSlot(machineInv, i, 0, 0));
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 0, 0));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 0, 0));
        }
    }

    private static boolean isOutput(int slot, Layout layout) {
        for (int i : layout.outputs()) if (i == slot) return true;
        return false;
    }

    /** Output wells: players may take but never insert (SF4 output-slot rule). */
    private static final class OutputSlot extends Slot {
        OutputSlot(Container c, int slot, int x, int y) {
            super(c, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    private static boolean isFunctional(int slot, Layout layout) {
        for (int i : layout.inputs()) if (i == slot) return true;
        for (int i : layout.outputs()) if (i == slot) return true;
        return slot == layout.extraSlot();
    }

    /** A slot the player cannot interact with (borders and progress display). */
    private static final class DecoSlot extends Slot {
        DecoSlot(Container c, int slot, int x, int y) {
            super(c, slot, x, y);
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

    @Override
    public void clicked(int slotId, int button, net.minecraft.world.inventory.ContainerInput type,
            Player player) {
        if (layout == REFINERY_LAYOUT && type == net.minecraft.world.inventory.ContainerInput.PICKUP
                && stillValid(player) && slots.getFirst().container instanceof MachineContainer machine
                && "ELECTRIC_GOLD_REFINERY".equals(machine.storage.blockMap().get(posKey))) {
            for (int i = 0; i < REFINERY_OPTIONS.length; i++) {
                if (slotId != REFINERY_OPTIONS[i]) continue;
                machine.state().putInt("goldTier", i);
                machine.storage.touchMachines();
                sendAllDataToRemote();
                return;
            }
        }
        if (buttons != null && slotId >= 0 && slotId < 54
                && player instanceof net.minecraft.server.level.ServerPlayer sp
                && buttons.onButton(slotId, button, type, sp, posKey)) {
            // Handled button: swallow + resync so no ghost item stays carried.
            this.sendAllDataToRemote();
            return;
        }
        super.clicked(slotId, button, type, player);
    }

    /** Shift-click insertion follows the layout's ordered recipe cells. Unlike
     *  bulk cargo compaction, an empty earlier cell wins before merging into a
     *  later matching cell; shaped crafters encode meaning in those positions.
     *  Merges are written back through the container because MachineContainer
     *  decodes immutable state copies on every read. */
    private static int insertIntoFirstInput(MachineContainer machine, ItemStack stack) {
        for (int input : machine.layout.inputs()) {
            ItemStack current = machine.getItem(input);
            if (current.isEmpty()) {
                int moved = Math.min(stack.getCount(), stack.getMaxStackSize());
                machine.setItem(input, stack.copyWithCount(moved));
                return moved;
            }
            if (!ItemStack.isSameItemSameComponents(current, stack)
                    || current.getCount() >= current.getMaxStackSize()) {
                continue;
            }
            int moved = Math.min(stack.getCount(), current.getMaxStackSize() - current.getCount());
            current.grow(moved);
            machine.setItem(input, current);
            return moved;
        }
        return 0;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        MachineContainer machine = slots.getFirst().container instanceof MachineContainer mc ? mc : null;
        boolean machineSource = index < 54 && machine != null;
        if (index < 54) {
            int before = stack.getCount();
            if (!moveItemStackTo(stack, 54, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
            if (machineSource) {
                int moved = before - stack.getCount();
                if (moved > 0) {
                    machine.removeItem(index, moved);
                }
            }
        } else {
            if (layout.inputs().length == 0 || machine == null) {
                return ItemStack.EMPTY;
            }
            int moved = insertIntoFirstInput(machine, stack);
            if (moved <= 0) {
                return ItemStack.EMPTY;
            }
            stack.shrink(moved);
        }
        if (machineSource) {
            slot.setChanged();
        } else if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        // vanilla container rule: menus close past 8 blocks — an always-true
        // stillValid left menus open across teleports, so clicks written
        // afterward landed in the far-away machine that opened the menu
        // (the round-4 "furnace eats input" ghost: the ore sat in a void
        // machine 65 blocks below the player).
        if (posKey == null) {
            return true;
        }
        try {
            String[] parts = posKey.substring(posKey.indexOf(';') + 1).split(";");
            double dx = Integer.parseInt(parts[0]) + 0.5 - player.getX();
            double dy = Integer.parseInt(parts[1]) + 0.5 - player.getY();
            double dz = Integer.parseInt(parts[2]) + 0.5 - player.getZ();
            return dx * dx + dy * dy + dz * dz <= 64.0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Open the machine UI for a tracked block position. */
    public static void open(Player player, String posKey, String title) {
        open(player, posKey, title, null, null);
    }

    /**
     * Open the machine UI with extra decorative icons and a click handler for
     * them (used by the programmable android UI).
     */
    public static void open(Player player, String posKey, String title,
            java.util.Map<Integer, ItemStack> icons, ButtonHandler buttons) {
        MachineContainer container = new MachineContainer(posKey, player);
        if (icons != null) {
            for (var e : icons.entrySet()) {
                container.setItem(e.getKey(), e.getValue());
            }
        }
        // the window textures draw the standard slot wells, which don't fit these layouts
        Component windowTitle = container.layout == LOADER_LAYOUT || container.layout == UNLOADER_LAYOUT
                || container.layout == REFINERY_LAYOUT
                ? Component.literal(title)
                : com.slimefun.fabric.ComputerGui.windowTitle(title, com.slimefun.fabric.ComputerGui.familyFor(title));
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new MachineMenu(syncId, inv, container, posKey, buttons),
                windowTitle));
    }

    // ----------------------------------------------------------------

    /** Container view over the stored machine state. */
    private static final class MachineContainer implements Container {
        private final String key;
        private final SlimefunStorage storage;
        private final Player player;
        private final Layout layout;
        private final SimpleContainer border = new SimpleContainer(1);
        // decorative-slot icon overrides (android Edit Script / Pause buttons):
        // setItem on a chrome slot records the icon here instead of vanishing,
        // and getItem prefers it over the computed chrome.
        private final java.util.Map<Integer, ItemStack> iconOverrides = new java.util.HashMap<>();

        MachineContainer(String key, Player player) {
            this.key = key;
            this.player = player;
            this.storage = SlimefunStorage.get(player.level().getServer());
            this.layout = layoutFor(this.storage.blockMap().get(key));
            if (layout == CHICKEN_LAYOUT) {
                recoverOverflow("out", layout.outputs().length);
            } else if (layout == EXCITATION_LAYOUT && state().getStringOr("gce_op", "").isEmpty()) {
                recoverOverflow("in", layout.inputs().length);
            } else if (this.storage.blockMap().get(key) != null
                    && FluffyElectric.owns(this.storage.blockMap().get(key))) {
                // machines placed before their upstream layout had more slots
                recoverOverflow("in", layout.inputs().length);
                recoverOverflow("out", layout.outputs().length);
            }
        }

        private void recoverOverflow(String section, int size) {
            CompoundTag state = state();
            ListTag inv = state.getListOrEmpty(section);
            for (int i = size; i < inv.size(); i++) {
                ItemStack overflow = Electric.decodeStack(inv.getCompoundOrEmpty(i));
                if (!overflow.isEmpty()) {
                    ItemStack remaining = Electric.insertIntoMachineList(state, section, overflow, size);
                    if (remaining.getCount() != overflow.getCount()) {
                        Electric.writeSlot(inv, i, remaining);
                        storage.touchMachines();
                    }
                }
            }
        }

        /** Computer-screen chrome: row 0 = status lamp + title chip on black bezel,
         *  interior dead space = light screen surface, bottom row = energy gauge. */
        private ItemStack deco(int slot) {
            String id = storage.blockMap().get(key);
            if (layout == REFINERY_LAYOUT) {
                for (int i = 0; i < REFINERY_OPTIONS.length; i++) {
                    if (slot == REFINERY_OPTIONS[i]) return com.slimefun.fabric.FoxyProduction.refineryOption(i);
                }
                if (slot == 32) {
                    ItemStack current = com.slimefun.fabric.FoxyProduction.refineryOption(state().getIntOr("goldTier", -1));
                    current.set(DataComponents.CUSTOM_NAME,
                            Component.literal("Current Recipe: ").append(current.getHoverName()));
                    return current;
                }
                var pane = slot == 11 || slot == 12 || slot == 13 || slot == 20 || slot == 22
                        || slot == 29 || slot == 31 || slot == 38 || slot == 39 || slot == 40
                        ? Items.STAINED_GLASS_PANE.cyan()
                        : slot == 15 || slot == 16 || slot == 17 || slot == 24 || slot == 26
                        || slot == 33 || slot == 35 || slot == 42 || slot == 43 || slot == 44
                        ? Items.STAINED_GLASS_PANE.orange() : Items.STAINED_GLASS_PANE.gray();
                return new ItemStack(pane);
            }
            if (layout == LOADER_LAYOUT || layout == UNLOADER_LAYOUT) {
                return backpackBorder(layout, slot);
            }
            long charge = storage.charge(key);
            long capacity = 0;
            var cfg = id != null ? Electric.machine(id) : null;
            if (cfg != null) {
                capacity = cfg.capacity();
            }
            if (slot == 0) {
                boolean working = state().getIntOr("progress", 0) > 0;
                boolean powered = capacity == 0 || charge > 0;
                return com.slimefun.fabric.ComputerGui.lamp(powered, working);
            }
            if (slot == 4) {
                var def = id != null ? com.slimefun.fabric.SlimefunItems.get(id) : null;
                String name = def != null ? def.name().getString() : "Machine";
                return com.slimefun.fabric.ComputerGui.titleChip(name);
            }
            if (slot >= 45) {
                // energy strip: cells fill left-to-right with charge fraction
                if (capacity <= 0) {
                    return ItemStack.EMPTY;
                }
                int pct = (int) Math.min(100, charge * 100 / capacity);
                boolean filled = (slot - 45) < Math.round(charge * 9.0 / capacity);
                var energyLook = id != null ? com.slimefun.fabric.horizons.Visuals.of(id) : null;
                return com.slimefun.fabric.ComputerGui.energyCell(filled, pct, charge, capacity,
                        energyLook != null ? energyLook.discipline() : null);
            }
            // texture-driven interface: the window texture carries the frame,
            // labels and slot wells — dead chrome slots stay empty so nothing
            // double-draws over it. Live data (lamp/title/energy/progress) remain.
            return ItemStack.EMPTY;
        }

        /** Upstream's pane borders; these two machines have no lamp or energy strip. */
        private static ItemStack backpackBorder(Layout layout, int slot) {
            var pane = Items.STAINED_GLASS_PANE.gray();
            if (layout == LOADER_LAYOUT) {
                if (slot <= 9 || slot == 17 || slot == 18 || (slot >= 26 && slot <= 35)) {
                    pane = Items.STAINED_GLASS_PANE.cyan();
                } else if (slot == 43 || slot == 44 || slot == 52) {
                    pane = Items.STAINED_GLASS_PANE.orange();
                } else if (slot == 36 || slot == 37 || slot == 46) {
                    pane = Items.STAINED_GLASS_PANE.yellow();
                }
            } else if (slot == 1 || slot == 9 || slot == 10) {
                pane = Items.STAINED_GLASS_PANE.cyan();
            } else if (slot >= 18) {
                pane = Items.STAINED_GLASS_PANE.orange();
            }
            ItemStack stack = new ItemStack(pane);
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(" "));
            return stack;
        }

        private CompoundTag state() {
            return storage.machineState(key);
        }

        private String section(int slot) {
            for (int i = 0; i < layout.inputs().length; i++) if (layout.inputs()[i] == slot) return "in:" + i;
            for (int i = 0; i < layout.outputs().length; i++) if (layout.outputs()[i] == slot) return "out:" + i;
            if (slot == layout.extraSlot()) return layout.extraSection() + ":0";
            return null;
        }

        private ListTag list(String section) {
            return state().getListOrEmpty(section.substring(0, section.indexOf(':')));
        }

        @Override
        public int getContainerSize() {
            return 54;
        }

        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public ItemStack getItem(int slot) {
            if (slot == layout.progressSlot()) {
                CompoundTag machineState = state();
                int progress = machineState.getIntOr("progress", 0);
                int max = machineState.getIntOr("progress_max", 0);
                if (layout == EXCITATION_LAYOUT || layout == CHICKEN_LAYOUT) {
                    if (machineState.getStringOr("gce_op", "").isEmpty()) {
                        return ComputerGui.bezel();
                    }
                    ItemStack icon = Electric.decodeStack(machineState.getCompoundOrEmpty("gce_icon"));
                    if (icon.isEmpty() && layout == EXCITATION_LAYOUT) {
                        ItemStack output = Electric.decodeStack(machineState.getCompoundOrEmpty("gce_output"));
                        if (!output.is(Items.EGG)) {
                            icon = output;
                        }
                    }
                    if (icon.isEmpty()) {
                        icon = SlimefunItems.stack("GCE_POCKET_CHICKEN");
                    }
                    double fraction = max <= 0 ? 1.0 : Math.min(1.0, (double) progress / max);
                    icon.set(DataComponents.CUSTOM_NAME, icon.getHoverName().copy().append(
                            Component.literal(" " + ComputerGui.bar(fraction, 8) + " §f" + Math.round(fraction * 100) + "%")));
                    return icon;
                }
                String machineId = storage.blockMap().get(key);
                var look = machineId != null ? com.slimefun.fabric.horizons.Visuals.of(machineId) : null;
                String discipline = look != null ? look.discipline() : null;
                if (progress <= 0 || max <= 0) {
                    return ComputerGui.idleProgress(discipline);
                }
                return ComputerGui.progress(Math.min(1.0, (double) progress / max), discipline);
            }
            String section = section(slot);
            if (section == null) {
                ItemStack override = iconOverrides.get(slot);
                return override != null ? override : deco(slot);
            }
            int idx = Integer.parseInt(section.substring(section.indexOf(':') + 1));
            ListTag inv = list(section);
            return idx < inv.size() ? Electric.decodeStack(inv.getCompoundOrEmpty(idx)) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack cur = getItem(slot);
            if (cur.isEmpty() || section(slot) == null) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = cur.split(amount);
            setItem(slot, cur);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack cur = getItem(slot);
            if (section(slot) != null) {
                setItem(slot, ItemStack.EMPTY);
            }
            return cur;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            String section = section(slot);
            if (section == null) {
                if (stack.isEmpty()) {
                    iconOverrides.remove(slot);
                } else {
                    iconOverrides.put(slot, stack);
                }
                return;
            }
            int idx = Integer.parseInt(section.substring(section.indexOf(':') + 1));
            ListTag inv = list(section);
            while (inv.size() <= idx) {
                inv.add(new CompoundTag());
            }
            inv.set(idx, Electric.encodeStack(stack));
            String sectionKey = section.substring(0, section.indexOf(':'));
            state().put(sectionKey, inv);
            storage.touchMachines();
        }

        @Override
        public void setChanged() {
            storage.touchMachines();
        }

        @Override
        public boolean stillValid(Player p) {
            // vanilla container rule: menus close past 8 blocks — an always-true
            // stillValid left menus open across teleports, so clicks written
            // afterward landed in the far-away machine that opened the menu
            // (the round-4 "furnace eats input" ghost: the ore sat in a void
            // machine 65 blocks below the player).
            try {
                String[] parts = key.substring(key.indexOf(';') + 1).split(";");
                double dx = Integer.parseInt(parts[0]) + 0.5 - p.getX();
                double dy = Integer.parseInt(parts[1]) + 0.5 - p.getY();
                double dz = Integer.parseInt(parts[2]) + 0.5 - p.getZ();
                return dx * dx + dy * dy + dz * dz <= 64.0;
            } catch (RuntimeException e) {
                return false;
            }
        }

        @Override
        public void clearContent() {}
    }
}
