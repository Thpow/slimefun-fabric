package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

/**
 * CrystamaeHistoria stave configurator upstream-exact 45-slot chest menu.
 * Layout from upstream StaveConfigurator: stave input 19, remove-plates button 12,
 * save-stave button 30, plate slots left-click 14 / right-click 16 /
 * shift-left-click 32 / shift-right-click 34, spell-slot note panes 5/7/41/43.
 * Spell data rides visible lore lines per the vanilla-client rule (upstream uses
 * hidden PDC): stave lines "Slot / SPELL / Crysta: N", plate lines
 * "Spell: SPELL / Crysta: N".
 */
public final class CrystamaeConfigurator {

    private static final int STAVE_SLOT = 19;
    private static final int REMOVE_PLATES = 12;
    private static final int ADD_PLATES = 30;
    private static final int[] PLATE_SLOTS = {14, 16, 32, 34};
    private static final String[] SLOT_NAMES = {
            "Left Click", "Right Click", "Shift Left Click", "Shift Right Click"};
    private static final int[] NOTE_SLOTS = {5, 7, 41, 43};

    private CrystamaeConfigurator() {}

    /** NBT-backed 45-slot container persisted in machine state "cfgmenu". */
    private static final class CfgContainer extends net.minecraft.world.SimpleContainer {
        private final SlimefunStorage st;
        private final String key;

        CfgContainer(SlimefunStorage st, String key) {
            super(45);
            this.st = st;
            this.key = key;
            net.minecraft.nbt.CompoundTag state = st.machineState(key);
            net.minecraft.nbt.ListTag menu = state.getListOrEmpty("cfgmenu");
            for (int i = 0; i < 45 && i < menu.size(); i++) {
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
            net.minecraft.nbt.ListTag menu = state.getListOrEmpty("cfgmenu");
            while (menu.size() < 45) {
                menu.add(new net.minecraft.nbt.CompoundTag());
            }
            menu.set(slot, stack.isEmpty()
                    ? new net.minecraft.nbt.CompoundTag()
                    : com.slimefun.fabric.electric.Electric.encodeStack(stack));
            state.put("cfgmenu", menu);
            st.touchMachines();
        }
    }

    static void open(ServerPlayer player, Level level, BlockPos pos) {
        String key = level.dimension().identifier().toString() + ";"
                + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        CfgContainer container = new CfgContainer(storage, key);
        paintStatic(container);
        player.openMenu(new net.minecraft.world.SimpleMenuProvider((containerId, inventory, p) ->
                new net.minecraft.world.inventory.ChestMenu(
                        net.minecraft.world.inventory.MenuType.GENERIC_9x5, containerId, inventory, container, 5) {
                    @Override
                    public void clicked(int slotId, int button, net.minecraft.world.inventory.ContainerInput type,
                            net.minecraft.world.entity.player.Player clicker) {
                        if (slotId == REMOVE_PLATES) {
                            removePlates(container);
                            resyncStatics(container);
                            return;
                        }
                        if (slotId == ADD_PLATES) {
                            addPlates(container);
                            resyncStatics(container);
                            return;
                        }
                        if (slotId >= 0 && slotId < 45 && slotId != STAVE_SLOT && !isPlateSlot(slotId)) {
                            return; // background/note slots are inert
                        }
                        super.clicked(slotId, button, type, clicker);
                        // reject non-plates in plate slots, non-staves in stave slot
                        for (int plateSlot : PLATE_SLOTS) {
                            ItemStack s = container.getItem(plateSlot);
                            if (!s.isEmpty() && !"CRY_CHARGED_PLATE_1".equals(SlimefunItems.idOf(s))) {
                                eject(clicker, container, plateSlot);
                            }
                        }
                        ItemStack stave = container.getItem(STAVE_SLOT);
                        if (!stave.isEmpty()) {
                            String sid = SlimefunItems.idOf(stave);
                            if (sid == null || !sid.matches("CRY_STAVE_[123]") || stave.getCount() != 1) {
                                eject(clicker, container, STAVE_SLOT);
                            }
                        }
                        resyncStatics(container);
                    }

                    private void eject(net.minecraft.world.entity.player.Player clicker,
                            CfgContainer container, int slot) {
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
                        if (index >= 45 && index < slots.size()) {
                            String sid = SlimefunItems.idOf(stack);
                            boolean isPlate = "CRY_CHARGED_PLATE_1".equals(sid);
                            boolean isStave = sid != null && sid.matches("CRY_STAVE_[123]") && stack.getCount() == 1;
                            boolean moved = false;
                            if (isPlate) {
                                for (int ps : PLATE_SLOTS) {
                                    if (container.getItem(ps).isEmpty()
                                            && moveItemStackTo(stack, ps, ps + 1, false)) {
                                        moved = true;
                                        break;
                                    }
                                }
                            } else if (isStave) {
                                moved = moveItemStackTo(stack, STAVE_SLOT, STAVE_SLOT + 1, false);
                            }
                            if (!moved) {
                                return ItemStack.EMPTY;
                            }
                        } else {
                            if (!moveItemStackTo(stack, 45, slots.size(), true)) {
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
                }, com.slimefun.fabric.ComputerGui.windowTitle("Stave Configurator", "magic")));
    }

    private static boolean isPlateSlot(int slot) {
        for (int ps : PLATE_SLOTS) {
            if (ps == slot) {
                return true;
            }
        }
        return false;
    }

    /** Upstream REMOVE_PLATES: read the stave's configured spells off its visible
     *  lore, materialize charged plates into the matching plate slots and strip
     *  the lines from the stave. */
    private static void removePlates(CfgContainer container) {
        ItemStack stave = container.getItem(STAVE_SLOT);
        String sid = SlimefunItems.idOf(stave);
        if (stave.isEmpty() || sid == null || !sid.matches("CRY_STAVE_[123]") || stave.getCount() != 1) {
            return;
        }
        var lore = stave.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
var lines = new ArrayList<>(lore.lines());
        boolean changed = false;
        for (int i = 0; i < SLOT_NAMES.length; i++) {
            String prefix = SLOT_NAMES[i] + " / ";
            for (int l = 0; l < lines.size(); l++) {
                String line = lines.get(l).getString();
                if (!line.startsWith(prefix)) {
                    continue;
                }
                String rest = line.substring(prefix.length());
                int sep = rest.indexOf(" / Crysta: ");
                if (sep < 0) {
                    continue;
                }
                String spellId = rest.substring(0, sep);
                String crysta = rest.substring(sep + " / Crysta: ".length());
                if (!container.getItem(PLATE_SLOTS[i]).isEmpty()) {
                    continue; // upstream replaces regardless, but never destroy a plate
                }
                ItemStack plate = SlimefunItems.stack("CRY_CHARGED_PLATE_1");
                var pl = new ArrayList<>(plate.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
                pl.add(Component.literal("Spell: " + spellId + " / Crysta: " + crysta));
                plate.set(DataComponents.LORE, new ItemLore(pl));
                container.setItem(PLATE_SLOTS[i], plate);
                lines.remove(l);
                changed = true;
                break;
            }
        }
        if (changed) {
            stave.set(DataComponents.LORE, new ItemLore(lines));
            container.setItem(STAVE_SLOT, stave);
        }
    }

    /** Upstream ADD_PLATES: write each plate slot's charged plate onto the stave
     *  (only when the stave has no configured slots, matching upstream's
     *  staveIsEmpty requirement), then clear the plate slots. */
    private static void addPlates(CfgContainer container) {
        ItemStack stave = container.getItem(STAVE_SLOT);
        String sid = SlimefunItems.idOf(stave);
        if (stave.isEmpty() || sid == null || !sid.matches("CRY_STAVE_[123]") || stave.getCount() != 1) {
            return;
        }
        boolean anyPlate = false;
        for (int ps : PLATE_SLOTS) {
            if (!container.getItem(ps).isEmpty()) {
                anyPlate = true;
            }
        }
        if (anyPlate) {
            // proceed to add plates
        } else {
            return;
        }
        var lines = new ArrayList<>(stave.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        for (String label : CrystamaeHistoriaMagic.SLOT_LABELS) {
            String prefix = label + " / ";
            if (lines.stream().anyMatch(l -> l.getString().startsWith(prefix))) {
                return; // stave not empty — upstream refuses
            }
        }
        for (int i = 0; i < PLATE_SLOTS.length; i++) {
            ItemStack plate = container.getItem(PLATE_SLOTS[i]);
            if (plate.isEmpty() || !"CRY_CHARGED_PLATE_1".equals(SlimefunItems.idOf(plate))) {
                continue;
            }
            for (Component line : plate.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
                String text = line.getString();
                if (text.startsWith("Spell: ") && text.contains(" / Crysta: ")) {
                    String rest = text.substring("Spell: ".length());
                    lines.add(Component.literal(SLOT_NAMES[i] + " / " + rest));
                    break;
                }
            }
        }
        stave.set(DataComponents.LORE, new ItemLore(lines));
        container.setItem(STAVE_SLOT, stave);
        for (int ps : PLATE_SLOTS) {
            container.setItem(ps, ItemStack.EMPTY);
        }
    }

    /** Static panes make the layout readable without the resource pack; they are
     *  rewritten on open and after every click (players can otherwise pick them up,
     *  which upstream's locked menu prevents by design). */
    private static void paintStatic(CfgContainer container) {
        resyncStatics(container);
    }

    private static void resyncStatics(CfgContainer container) {
        ItemStack remove = buttonPane(net.minecraft.world.item.Items.STAINED_GLASS_PANE.red(), "Remove plates");
        ItemStack save = buttonPane(net.minecraft.world.item.Items.STAINED_GLASS_PANE.lime(), "Save stave");
        // only repaint when absent so click-resyncs do not churn NBT writes
        if (container.getItem(REMOVE_PLATES).isEmpty()) {
            container.setItem(REMOVE_PLATES, remove);
        }
        if (container.getItem(ADD_PLATES).isEmpty()) {
            container.setItem(ADD_PLATES, save);
        }
        String[] noteNames = {"Left Click slot", "Right Click slot", "Shift Left Click slot", "Shift Right Click slot"};
        for (int i = 0; i < NOTE_SLOTS.length; i++) {
            if (container.getItem(NOTE_SLOTS[i]).isEmpty()) {
                container.setItem(NOTE_SLOTS[i], buttonPane(
                        net.minecraft.world.item.Items.STAINED_GLASS_PANE.cyan(), noteNames[i]));
            }
        }
    }

    private static ItemStack buttonPane(net.minecraft.world.item.Item item, String name) {
        ItemStack pane = new ItemStack(item);
        pane.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return pane;
    }
}
