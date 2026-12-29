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
        int kalpa = view.getIntOr("kalpa", 0);
        String kalpaLine = kalpa > 0 ? "§7Kalpa: §f" + kalpa : "§7Kalpa: §8none";
        c.setItem(19, named(Items.BOOK, "§f" + rankName + " §7— rank " + rank,
                "§7Insight: §f" + insight,
                "§7Lifetime: §f" + view.getLongOr("insightTotal", 0),
                kalpaLine));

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
        if (next == null && rank >= 13) {
            var demand = StillData.kalpaRenunciation(player.getUUID(), kalpa);
            long cost = StillData.kalpaCost(kalpa);
            int auraBonus = StillData.kalpaAuraBonus(kalpa + 1);
            if (demand != null) {
                c.setItem(25, named(Items.NETHER_STAR, "§fNext: Kalpa " + (kalpa + 1),
                        "§7Cost: §f" + cost + " Insight",
                        "§7Offering: §f" + demand.count() + "x " + demand.sfId(),
                        "§7Aura radius after completion: §f+" + auraBonus,
                        "§7Garden wonders after completion: §f"
                                + StillWonders.usedSlots(storage, player.getUUID())
                                + " / " + (kalpa + 1),
                        "§7Place the offering in the alms bowl,",
                        "§7then complete one sitting."));
            }
        } else if (next != null) {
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
                    "§7Place the offering in the alms bowl,",
                    "§7then complete one sitting."));
        }

        // siddhi map: every personal siddhi visual carries a switch here.
        // Two seven-wide shelves keep room for the high-rank visuals without
        // touching the main practice icons or the lower bezel.
        c.setItem(27, named(Items.ENDER_EYE, "§8Siddhi visuals",
                "§7Each flourish of the path can be hidden.",
                "§7The power beneath it is never switched."));
        int[] visualSlots = {28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
        int visualIndex = 0;
        for (StillVisuals.Visual visual : StillVisuals.Visual.values()) {
            int slot = visualSlots[visualIndex++];
            boolean shown = StillVisuals.on(storage, player.getUUID(), visual);
            var lines = new java.util.ArrayList<String>();
            for (String lore : visual.lore()) {
                lines.add("§7" + lore);
            }
            lines.add("§7Unlocks at rank §f" + visual.rank() + "§7.");
            lines.add(shown ? "§aShown — click to hide" : "§8Hidden — click to show");
            c.setItem(slot, named(visual.icon(),
                    (shown ? "§f" : "§8") + visual.label(),
                    lines.toArray(new String[0])));
            actions.put(slot, () -> {
                boolean nowShown = StillVisuals.toggle(storage, player.getUUID(), visual);
                if (!nowShown) {
                    StillVisuals.clearLive(player, visual);
                }
                open(player);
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

    /** The vow menu opened from a sanctuary bell: seven vows, click to take. */
    public static void openVows(ServerPlayer player) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        var view = storage.still(player.getUUID());
        var vowsTag = view.getCompoundOrEmpty("vows");
        var c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        for (int i = 0; i < 54; i++) {
            c.setItem(i, ComputerGui.screen());
        }
        for (int i = 0; i < 9; i++) {
            c.setItem(i, ComputerGui.bezel());
            c.setItem(45 + i, ComputerGui.bezel());
        }
        c.setItem(4, ComputerGui.titleChip("Vows"));
        String[] vowIds = {"quiet_hands", "non_harm", "open_hand", "bare", "tending", "one_bowl", "no_flight"};
        String[] vowNames = {"Quiet hands", "Non-harm", "Open hand", "Bare", "Tending", "One bowl", "No flight"};
        String[] vowText = {
            "§7No running machine within the garden.",
            "§7Kill nothing.",
            "§7Practise with nine or fewer full slots.",
            "§7Practise with no armour.",
            "§7Tend the garden every day you log in.",
            "§7Eat only food cooked by hand. §8(slice 5)",
            "§7No elytra, jetpack or granted flight."};
        net.minecraft.world.item.Item[] icons = {Items.HOPPER, Items.IRON_SWORD, Items.CHEST,
                Items.LEATHER_CHESTPLATE, Items.WHEAT_SEEDS, Items.BOWL, Items.ELYTRA};
        long now = System.currentTimeMillis();
        for (int i = 0; i < vowIds.length; i++) {
            String vowId = vowIds[i];
            var vow = vowsTag.getCompoundOrEmpty(vowId);
            long since = vow.getLongOr("since", 0);
            long broken = vow.getLongOr("broken", 0);
            String status;
            if (since > 0) {
                long days = (now - since) / (24L * 3600 * 1000);
                status = days >= 3 ? "§aKept — counting toward the multiplier"
                        : "§eKept for " + days + " day(s) — counts after three";
            } else if (broken > 0 && now - broken < StillVows.RETAKE_MILLIS) {
                status = "§cBroken — cannot be retaken yet";
            } else {
                status = "§7Not taken. Click to take the vow.";
            }
            int slot = 19 + i;
            c.setItem(slot, named(icons[i], "§f" + vowNames[i], vowText[i], status));
            if (since <= 0 && !(broken > 0 && now - broken < StillVows.RETAKE_MILLIS)) {
                actions.put(slot, () -> {
                    String error = StillVows.take(player, vowId);
                    player.sendSystemMessage(Component.literal(error != null ? "§7" + error
                            : "§8The vow of " + vowId + " is taken."), true);
                    player.closeContainer();
                });
            }
        }
        open9x6(player, c, actions, ComputerGui.windowTitle("Vows", "magic"));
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
