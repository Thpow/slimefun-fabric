package com.slimefun.fabric;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Shared "computer screen" visual language for all chest-menu GUIs — vanilla
 * items only, no resource-pack dependency: black bezel frame, light-gray screen
 * surface, cyan window-title chip, unicode-block progress bars, a bottom-row
 * energy gauge that physically fills left-to-right, and a corner status lamp.
 */
public final class ComputerGui {

    private ComputerGui() {}

    public static ItemStack bezel() {
        return named(new ItemStack(Items.STAINED_GLASS_PANE.black()), " ");
    }

    public static ItemStack screen() {
        return named(new ItemStack(Items.STAINED_GLASS_PANE.lightGray()), " ");
    }

    /** Top-row title chip: machine name in cyan on dark pane. */
    public static ItemStack titleChip(String name) {
        return named(new ItemStack(Items.STAINED_GLASS_PANE.cyan()),
                "§b▸ §f" + name);
    }

    /** Corner lamp: lime = online, red = no power, amber = stalled/idle. */
    public static ItemStack lamp(boolean powered, boolean working) {
        if (!powered) {
            return named(new ItemStack(Items.STAINED_GLASS_PANE.red()), "§c● OFFLINE");
        }
        if (working) {
            return named(new ItemStack(Items.STAINED_GLASS_PANE.lime()), "§a● RUNNING");
        }
        return named(new ItemStack(Items.STAINED_GLASS_PANE.orange()), "§6● IDLE");
    }

    private static final String BLOCKS = "▏▎▍▌▋▊▉█";

    /** Unicode block progress bar, width cells wide, plus item icon. */
    public static String bar(double fraction, int width) {
        double clamped = Math.max(0, Math.min(1, fraction));
        double total = clamped * width * 8;
        int full = (int) (total / 8);
        int partial = (int) (total % 8);
        StringBuilder sb = new StringBuilder("§a");
        for (int i = 0; i < full; i++) {
            sb.append('█');
        }
        if (full < width) {
            if (partial > 0) {
                sb.append(BLOCKS.charAt(partial - 1));
            }
            sb.append("§8");
            int used = full + (partial > 0 ? 1 : 0);
            for (int i = used; i < width; i++) {
                sb.append('█');
            }
        }
        return sb.toString();
    }

    /** Progress display item: clock with block-bar + percent. */
    public static ItemStack progress(double fraction) {
        ItemStack clock = new ItemStack(Items.CLOCK);
        int pct = (int) Math.round(fraction * 100);
        clock.set(DataComponents.CUSTOM_NAME,
                Component.literal(bar(fraction, 8) + " §f" + pct + "%"));
        return clock;
    }

    public static ItemStack idleProgress() {
        ItemStack clock = new ItemStack(Items.CLOCK);
        clock.set(DataComponents.CUSTOM_NAME, Component.literal("§8████████ §7standby"));
        return clock;
    }

    /** Energy gauge pane for the bottom strip: green filled or dark empty. */
    public static ItemStack energyCell(boolean filled, int pct, int charge, int capacity) {
        ItemStack pane = new ItemStack(filled
                ? Items.STAINED_GLASS_PANE.lime() : Items.STAINED_GLASS_PANE.gray());
        pane.set(DataComponents.CUSTOM_NAME, Component.literal(
                "§e⚡ " + pct + "% §7(" + charge + " / " + capacity + " J)"));
        return pane;
    }

    /** Info chip for unused screen space in the guide/menu corners. */
    public static ItemStack info(String text) {
        return named(new ItemStack(Items.STAINED_GLASS_PANE.cyan()), "§b" + text);
    }

    private static ItemStack named(ItemStack stack, String legacyName) {
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(legacyName));
        return stack;
    }
}
