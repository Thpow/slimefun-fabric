package com.slimefun.fabric.still;

import com.slimefun.fabric.ComputerGui;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.guide.GuideMenu;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The path menu (opened by using a survey scroll in the air) and the sanctuary
 * survey breakdown. Rows: rank and progress, the next rank with its cost and
 * offering, today's budget and rested bank.
 */
public final class StillMenu {

    private StillMenu() {}

    public static void open(ServerPlayer player) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        var view = storage.still(player.getUUID());
        var c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        for (int i = 0; i < 54; i++) {
            c.setItem(i, ComputerGui.screen());
        }
        for (int i = 0; i < 9; i++) {
            c.setItem(i, ComputerGui.bezel());
            c.setItem(45 + i, ComputerGui.bezel());
        }
        c.setItem(4, ComputerGui.titleChip("The Still Path"));

        long insight = view.getLongOr("insight", 0);
        int rank = view.getIntOr("rank", 0);
        StillData.load();
        var rankName = rank == 0 ? "Unsworn" : StillData.rank(rank) != null
                ? StillData.rank(rank).name() : "?";
        c.setItem(19, named(Items.BOOK, "§f" + rankName + " §7— rank " + rank,
                "§7Insight: §f" + insight,
                "§7Lifetime: §f" + view.getLongOr("insightTotal", 0)));

        int spent = view.getIntOr("spentToday", 0);
        int allowance = StillBudget.allowance(view.copy());
        c.setItem(21, named(Items.CLOCK, "§fToday's practice",
                "§7Base spent: §f" + spent + " / " + allowance,
                "§7Rested bank: §f" + view.getIntOr("rested", 0),
                ComputerGui.bar(Math.min(1.0, allowance == 0 ? 0 : (double) spent / allowance), 8)));

        String seatKey = view.getStringOr("seat", "");
        if (!seatKey.isEmpty()) {
            var state = storage.machineStateOrNull(seatKey);
            int harmony = state != null ? StillHarmony.effectiveHarmony(state) : 0;
            int tier = state != null ? state.getIntOr("tier", 0) : 0;
            c.setItem(23, named(Items.BELL, "§fSanctuary §7— tier " + tier,
                    "§7Harmony: §f" + harmony + " / 1000",
                    ComputerGui.bar(harmony / 1000.0, 8)));
        } else {
            c.setItem(23, named(Items.BELL, "§7No consecrated seat",
                    "§7Use a survey scroll on a sanctuary core."));
        }

        StillData.RankDef next = StillData.rank(rank + 1);
        if (next != null) {
            var offering = new StringBuilder();
            for (int i = 0; i < next.renunciation().size(); i++) {
                var cost = next.renunciation().get(i);
                if (i > 0) {
                    offering.append("§7, ");
                }
                offering.append("§f").append(cost.count()).append("x ").append(cost.sfId());
            }
            c.setItem(25, named(Items.NETHER_STAR, "§fNext: " + next.name(),
                    "§7Cost: §f" + next.cost() + " Insight",
                    "§7Offering: " + offering,
                    "§aClick to ascend when ready"));
            actions.put(25, () -> {
                String error = StillPath.tryAscend(player);
                if (error != null) {
                    player.sendSystemMessage(Component.literal("§7" + error));
                }
                player.closeContainer();
            });
        }

        open9x6(player, c, actions, ComputerGui.windowTitle("The Still Path", "magic"));
    }

    /** Ten-row survey breakdown; unmeasured parts show as dormant. */
    public static void openSurvey(ServerPlayer player, net.minecraft.nbt.CompoundTag coreState) {
        var c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        for (int i = 0; i < 54; i++) {
            c.setItem(i, ComputerGui.screen());
        }
        for (int i = 0; i < 9; i++) {
            c.setItem(i, ComputerGui.bezel());
            c.setItem(45 + i, ComputerGui.bezel());
        }
        c.setItem(4, ComputerGui.titleChip("Garden survey"));
        var partsTag = coreState.getListOrEmpty("harmonyParts");
        String[] names = {"Palette", "Living things", "Water and stone", "Emptiness", "Balance",
                "Levels", "Light", "Character", "Quiet", "Craft and care"};
        boolean[] measured = {true, true, false, true, false, false, false, false, true, false};
        String[] advice = {
            "Too many kinds of block; remove some.",
            "Plant more species.",
            "Water and stone are not yet read.",
            "Open the garden; clear the clutter.",
            "Balance is not yet read.",
            "Terraces are not yet read.",
            "Lanterns are not yet read.",
            "Character is not yet read.",
            "Machines and noise crowd the garden.",
            "Care is not yet read."};
        for (int row = 0; row < 10; row++) {
            int slot = 10 + (row / 5) * 9 * 2 + (row % 5) + (row < 5 ? 0 : 0);
            // lay two columns of five rows: rows 1-2 left column, mirror right column
            slot = (row % 5) * 9 + 10 + (row >= 5 ? 4 : 0) + (row % 5 >= 0 ? 0 : 0);
            int score = row < partsTag.size() ? partsTag.get(row).asInt().orElse(0) : 0;
            if (!measured[row]) {
                c.setItem(slot, named(Items.STAINED_GLASS_PANE.gray(),
                        "§8" + names[row] + " — not yet measured", "§8" + advice[row]));
            } else {
                c.setItem(slot, named(Items.STAINED_GLASS_PANE.lime(),
                        "§f" + names[row] + " §7" + score + " / 100",
                        ComputerGui.bar(score / 100.0, 8),
                        score < 50 ? "§7" + advice[row] : "§7Well kept."));
            }
        }
        int harmony = coreState.getIntOr("harmony", 0);
        c.setItem(49, named(Items.AMETHYST_CLUSTER, "§fHarmony §7" + harmony + " / 1000",
                ComputerGui.bar(harmony / 1000.0, 8)));
        open9x6(player, c, actions, ComputerGui.windowTitle("Garden survey", "magic"));
    }

    private static ItemStack named(net.minecraft.world.item.Item item, String name, String... lore) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        if (lore.length > 0) {
            var lines = new java.util.ArrayList<Component>();
            for (String line : lore) {
                lines.add(Component.literal(line));
            }
            stack.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(lines));
        }
        return stack;
    }

    private static void open9x6(ServerPlayer player, SimpleContainer c,
            Map<Integer, Runnable> actions, Component title) {
        try {
            player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                    (syncId, inventory, p) -> new GuideMenu(syncId, inventory, c, actions), title));
        } catch (Exception e) {
            player.sendSystemMessage(Component.literal("§7The menu failed to open."));
        }
    }
}
