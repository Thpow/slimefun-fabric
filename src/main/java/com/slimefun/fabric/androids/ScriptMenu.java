package com.slimefun.fabric.androids;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.item.component.ItemLore;

import com.slimefun.fabric.SlimefunStorage;

/**
 * Script editor for programmable androids — a chest menu rendering the
 * instruction list. Left-click an instruction to replace it, right-click to
 * delete it, shift-click to duplicate it; the "+" slot appends. Mirrors the
 * Slimefun4 script-editor interaction model.
 */
public final class ScriptMenu extends AbstractContainerMenu {

    private final String posKey;
    private final String androidId;
    private final List<String> script;

    private ScriptMenu(int syncId, Inventory inv, SimpleContainer c, String posKey,
            String androidId, List<String> script) {
        super(MenuType.GENERIC_9x6, syncId);
        this.posKey = posKey;
        this.androidId = androidId;
        this.script = script;
        for (int i = 0; i < 54; i++) {
            addSlot(new DecoSlot(c, i, 0, 0));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, 0, 0));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 0, 0));
        }
    }

    /** Open the editor for the android at {@code posKey}. */
    public static void open(Player player, String posKey, String androidId) {
        List<String> script = script(player, posKey);
        SimpleContainer c = new SimpleContainer(54);
        render(c, script, androidId);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new ScriptMenu(syncId, inv, c, posKey, androidId, script),
                Component.literal("Android Script Editor")));
    }

    static List<String> script(Player player, String posKey) {
        CompoundTag st = SlimefunStorage.get(player.level().getServer()).machineState(posKey);
        String[] parsed = Instructions.parse(st.getStringOr("script", Instructions.DEFAULT_SCRIPT));
        List<String> list = new ArrayList<>(List.of(parsed));
        if (list.size() > Instructions.MAX_SCRIPT_LENGTH) {
            list = new ArrayList<>(list.subList(0, Instructions.MAX_SCRIPT_LENGTH));
        }
        return list;
    }

    static void save(Player player, String posKey, List<String> script) {
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        st.machineState(posKey).putString("script", String.join("-", script));
        st.touchMachines();
    }

    private static void render(SimpleContainer c, List<String> script, String androidId) {
        Instructions.Type type = Instructions.androidType(androidId);
        for (int i = 0; i < 54; i++) {
            if (i < script.size()) {
                Instructions ins = Instructions.byName(script.get(i));
                ItemStack icon = new ItemStack(ins != null ? ins.icon() : Items.BARRIER);
                icon.set(DataComponents.CUSTOM_NAME, Component.literal(
                        (ins != null ? ins.name() : script.get(i))
                                + (i == 0 || i == script.size() - 1 ? "" : "  - click to edit")));
                if (ins == null || !type.allows(ins.type())) {
                    icon.set(DataComponents.LORE, new ItemLore(List.of(
                            Component.literal("This android cannot run this"))));
                }
                c.setItem(i, icon);
            } else if (i == script.size() && script.size() < Instructions.MAX_SCRIPT_LENGTH) {
                ItemStack add = new ItemStack(Items.DYE.lime());
                add.set(DataComponents.CUSTOM_NAME, Component.literal("+ Add instruction"));
                c.setItem(i, add);
            } else if (i == 45 || (script.size() >= 54 && i == 53)) {
                ItemStack back = new ItemStack(Items.OAK_DOOR);
                back.set(DataComponents.CUSTOM_NAME, Component.literal("< Back"));
                c.setItem(i, back);
            } else {
                ItemStack glass = new ItemStack(Items.STAINED_GLASS_PANE.black());
                glass.set(DataComponents.CUSTOM_NAME, Component.empty());
                c.setItem(i, glass);
            }
        }
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput type, Player player) {
        if (slotId < 0 || slotId >= 54
                || !(player instanceof net.minecraft.server.level.ServerPlayer sp)) {
            super.clicked(slotId, button, type, player);
            return;
        }
        int len = script.size();
        if (slotId == 45 || (len >= 54 && slotId == 53)) {
            Androids.openMenu(sp, posKey, androidId);
            return;
        }
        if (slotId == len && len < Instructions.MAX_SCRIPT_LENGTH) {
            InstructionMenu.open(sp, posKey, androidId, len - 1);
            return;
        }
        if (slotId > 0 && slotId < len - 1) {
            if (type == ContainerInput.QUICK_MOVE) {
                if (len < Instructions.MAX_SCRIPT_LENGTH) {
                    script.add(slotId + 1, script.get(slotId));
                    save(sp, posKey, script);
                    open(sp, posKey, androidId);
                }
            } else if (button == 1) {
                script.remove(slotId);
                save(sp, posKey, script);
                open(sp, posKey, androidId);
            } else {
                InstructionMenu.open(sp, posKey, androidId, slotId);
            }
            return;
        }
        if (slotId >= 0 && slotId < 54) {
            // Decorative grid slot: swallow + resync against ghost pickups.
            this.sendAllDataToRemote();
            return;
        }
        super.clicked(slotId, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    /** Chest menu of every instruction; picking one writes it into the script. */
    private static final class InstructionMenu extends AbstractContainerMenu {

        private final String posKey;
        private final String androidId;
        private final int editIdx;
        private final List<Instructions> order;

        private InstructionMenu(int syncId, Inventory inv, SimpleContainer c, String posKey,
                String androidId, int editIdx, List<Instructions> order) {
            super(MenuType.GENERIC_9x6, syncId);
            this.posKey = posKey;
            this.androidId = androidId;
            this.editIdx = editIdx;
            this.order = order;
            for (int i = 0; i < 54; i++) {
                addSlot(new DecoSlot(c, i, 0, 0));
            }
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(inv, col + row * 9 + 9, 0, 0));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col, 0, 0));
            }
        }

        static void open(net.minecraft.server.level.ServerPlayer player, String posKey,
                String androidId, int editIdx) {
            Instructions.Type type = Instructions.androidType(androidId);
            List<Instructions> order = new ArrayList<>();
            SimpleContainer c = new SimpleContainer(54);
            for (Instructions ins : Instructions.values()) {
                if (ins == Instructions.START || ins == Instructions.REPEAT) {
                    continue; // fixed endpoints, not pickable
                }
                ItemStack icon = new ItemStack(ins.icon());
                icon.set(DataComponents.CUSTOM_NAME, Component.literal(ins.name()));
                if (!type.allows(ins.type())) {
                    icon.set(DataComponents.LORE, new ItemLore(List.of(
                            Component.literal("Not supported by this android"))));
                }
                c.setItem(order.size(), icon);
                order.add(ins);
            }
            ItemStack back = new ItemStack(Items.OAK_DOOR);
            back.set(DataComponents.CUSTOM_NAME, Component.literal("< Back"));
            c.setItem(53, back);
            player.openMenu(new SimpleMenuProvider(
                    (syncId, inv, p) -> new InstructionMenu(syncId, inv, c, posKey, androidId,
                            editIdx, order),
                    Component.literal("Choose instruction")));
        }

        @Override
        public void clicked(int slotId, int button, ContainerInput type, Player player) {
            if (!(player instanceof net.minecraft.server.level.ServerPlayer sp)) {
                super.clicked(slotId, button, type, player);
                return;
            }
            if (slotId == 53) {
                ScriptMenu.open(sp, posKey, androidId);
                return;
            }
            if (slotId >= 0 && slotId < order.size()) {
                Instructions ins = order.get(slotId);
                if (!Instructions.androidType(androidId).allows(ins.type())) {
                    return;
                }
                List<String> script = ScriptMenu.script(sp, posKey);
                int idx = Math.min(editIdx, script.size() - 1);
                script.set(idx, ins.name());
                ScriptMenu.save(sp, posKey, script);
                ScriptMenu.open(sp, posKey, androidId);
                return;
            }
            super.clicked(slotId, button, type, player);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    private static final class DecoSlot extends Slot {
        DecoSlot(net.minecraft.world.Container c, int slot, int x, int y) {
            super(c, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player player) { return false; }

        @Override
        public boolean mayPlace(ItemStack stack) { return false; }
    }
}
