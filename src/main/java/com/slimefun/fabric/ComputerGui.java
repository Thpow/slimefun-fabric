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
        return progress(fraction, null);
    }

    /** Discipline variant (art direction 4.7): the same clock bar, but the item
     *  carries the animated per-discipline progress widget model. The clock
     *  base means pack-less clients still see a clock, exactly as before. */
    public static ItemStack progress(double fraction, String discipline) {
        ItemStack clock = new ItemStack(Items.CLOCK);
        int pct = (int) Math.round(fraction * 100);
        clock.set(DataComponents.CUSTOM_NAME,
                Component.literal(bar(fraction, 8) + " §f" + pct + "%"));
        widgetModel(clock, "progress", discipline);
        return clock;
    }

    public static ItemStack idleProgress() {
        return idleProgress(null);
    }

    public static ItemStack idleProgress(String discipline) {
        ItemStack clock = new ItemStack(Items.CLOCK);
        clock.set(DataComponents.CUSTOM_NAME, Component.literal("§8████████ §7standby"));
        widgetModel(clock, "progress", discipline);
        return clock;
    }

    /** Applies the animated widget item_model when the discipline is known. */
    private static void widgetModel(ItemStack stack, String kind, String discipline) {
        if (discipline == null || discipline.isEmpty()) {
            return;
        }
        if (com.slimefun.fabric.horizons.Palette.disciplines().containsKey(discipline)) {
            stack.set(DataComponents.ITEM_MODEL,
                    net.minecraft.resources.Identifier.parse(
                            "slimefun:widget/%s_%s".formatted(kind, discipline)));
        }
    }

    /** Energy gauge pane for the bottom strip: green filled or dark empty. */
    public static ItemStack energyCell(boolean filled, int pct, long charge, long capacity) {
        return energyCell(filled, pct, charge, capacity, null);
    }

    /** Discipline variant: filled cells carry the animated energy widget model. */
    public static ItemStack energyCell(boolean filled, int pct, long charge, long capacity, String discipline) {
        ItemStack pane = new ItemStack(filled
                ? Items.STAINED_GLASS_PANE.lime() : Items.STAINED_GLASS_PANE.gray());
        pane.set(DataComponents.CUSTOM_NAME, Component.literal(
                "§e⚡ " + pct + "% §7(" + EnergyFormat.format(charge) + " / " + EnergyFormat.format(capacity) + " J)"));
        if (filled) {
            widgetModel(pane, "energy", discipline);
        }
        return pane;
    }

    /** Info chip for unused screen space in the guide/menu corners. */
    public static ItemStack info(String text) {
        return named(new ItemStack(Items.STAINED_GLASS_PANE.cyan()), "§b" + text);
    }

    /** Negative-space-shifted GUI texture glyph + the machine name, for use as a
     *  chest-menu title. Without the resource pack the glyph chars are absent and
     *  the slot-based chrome carries the design alone (graceful fallback). */
    public static Component windowTitle(String name) {
        return windowTitle(name, "machine");
    }

    /** family: machine|furnace|industrial|crafter|energy|magic|guide — picks the
     *  per-family texture glyph (\\uE000..\\uE006 in generator order). */
    public static Component windowTitle(String name, String family) {
        return windowTitle(name, family, 6);
    }

    /** rows: 6 for full 9x6 chest windows, 3 for 9x3 menus (texture height and
     *  glyph range differ — 9x3 variants live at \uE020+). */
    /** "AV_INFUSION_ALTAR" -> "Av Infusion Altar" for bare-id callers. */
    public static String prettifyId(String id) {
        StringBuilder sb = new StringBuilder();
        for (String part : id.split("_")) {
            if (part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(part.charAt(0)).append(part.substring(1).toLowerCase());
        }
        return sb.toString();
    }

    public static Component windowTitle(String name, String family, int rows) {
        var font = net.minecraft.network.chat.Style.EMPTY.withFont(
                new net.minecraft.network.chat.FontDescription.Resource(
                        net.minecraft.resources.Identifier.parse("slimefun:gui")));
        int glyph = switch (rows) {
            case 3 -> 0xE020;
            case 1 -> 0xE040;
            case 2 -> 0xE060;
            case 4 -> 0xE080;
            case 5 -> 0xE0A0;
            default -> 0xE000;
        } + switch (family) {
            case "furnace" -> 1;
            case "industrial" -> 2;
            case "crafter" -> 3;
            case "energy" -> 4;
            case "magic" -> 5;
            case "guide" -> 6;
            case "atlas" -> 7;
            case "blueprint" -> 8;
            case "assembly" -> 9;
            default -> 0;
        };
        // Start at the window edge, then move back 169px after the 177px bitmap advance.
        String seq = "\uf803" + (char) glyph + "\uf807\uf805\uf803\uf800";
        return Component.empty()
                .append(Component.literal(seq).setStyle(font.withColor(0xFFFFFF)))
                .append(Component.literal(name).setStyle(
                        net.minecraft.network.chat.Style.EMPTY.withColor(0xC8D8E8)));
    }

    /** Layered window title (art direction 2.6, J2): frame glyph for the tier,
     *  layout glyph for the family, accent strip for the discipline, composited
     *  over each other with negative-space advances. The legacy overloads are
     *  untouched — callers that never pass tier/discipline get the exact same
     *  opaque-window title as before. Without the pack all glyphs are absent
     *  and the slot-based chrome carries the design, exactly as today. */
    public static Component windowTitle(String name, String family, int rows, int tier, String discipline) {
        var font = net.minecraft.network.chat.Style.EMPTY.withFont(
                new net.minecraft.network.chat.FontDescription.Resource(
                        net.minecraft.resources.Identifier.parse("slimefun:gui")));
        // advance of every window layer is 177 (176px bitmap + 1). The sequence
        // starts 8px left of the window edge (legacy offset), draws frame, then
        // returns to the origin before each later layer so they overlap exactly.
        // every layer draws at cursor -8 so they overlap exactly: after each
        // 177-advance glyph, back 177 returns there; the title text then steps
        // +8 forward to the vanilla inset. (back169 after the first layer would
        // leave layout/strip 8px right of the frame.)
        String back177 = "\uf807\uf805\uf804\uf800";   // -128-32-16-1 = -177
        StringBuilder seq = new StringBuilder();
        seq.append('\uf803').append(Glyphs.frame(tier, rows)).append(back177);
        seq.append(Glyphs.layout(family, rows)).append(back177);
        char strip = Glyphs.strip(discipline);
        if (strip != '\0') {
            seq.append(strip).append(back177);
        }
        seq.append("\uf808\uf808\uf808\uf808\uf808\uf808\uf808\uf808");
        return Component.empty()
                .append(Component.literal(seq.toString()).setStyle(font.withColor(0xFFFFFF)))
                .append(Component.literal(name).setStyle(
                        net.minecraft.network.chat.Style.EMPTY.withColor(0xC8D8E8)));
    }

    /** Chapter window title (art direction 2.7 continuation): the layered
     *  title plus the chapter's splash banner layer and its emblem glyph in
     *  the text flow before the name. Unknown chapters degrade to the plain
     *  layered title. */
    public static Component windowTitle(String name, String family, int rows, int tier,
            String discipline, String chapterId) {
        if (chapterId == null) {
            return windowTitle(name, family, rows, tier, discipline);
        }
        boolean known = false;
        for (String c : Glyphs.CHAPTERS) {
            if (c.equals(chapterId)) {
                known = true;
                break;
            }
        }
        if (!known) {
            return windowTitle(name, family, rows, tier, discipline);
        }
        var font = net.minecraft.network.chat.Style.EMPTY.withFont(
                new net.minecraft.network.chat.FontDescription.Resource(
                        net.minecraft.resources.Identifier.parse("slimefun:gui")));
        String back177 = "\uf807\uf805\uf804\uf800";   // -128-32-16-1 = -177
        StringBuilder seq = new StringBuilder();
        seq.append('\uf803').append(Glyphs.frame(tier, rows)).append(back177);
        seq.append(Glyphs.layout(family, rows)).append(back177);
        char strip = Glyphs.strip(discipline);
        if (strip != '\0') {
            seq.append(strip).append(back177);
        }
        seq.append(Glyphs.chapterSplash(chapterId)).append(back177);
        seq.append("\uf808\uf808\uf808\uf808\uf808\uf808\uf808\uf808");
        return Component.empty()
                .append(Component.literal(seq.toString()).setStyle(font.withColor(0xFFFFFF)))
                .append(Component.literal(String.valueOf(Glyphs.chapterEmblem(chapterId)) + " ")
                        .setStyle(font.withColor(0xFFFFFF)))
                .append(Component.literal(name).setStyle(
                        net.minecraft.network.chat.Style.EMPTY.withColor(0xC8D8E8)));
    }

    /** Convenience: resolve tier+discipline from the horizons visual table. */
    public static Component windowTitle(String name, String family, int rows, String machineId) {
        var look = com.slimefun.fabric.horizons.Visuals.of(machineId);
        if (look == null) {
            return windowTitle(name, family, rows, 2, null);
        }
        return windowTitle(name, family, rows, look.tier(), look.discipline());
    }

    /** classify a slimefun machine id into a texture family. */
    public static String familyFor(String machineId) {
        String id = machineId.toUpperCase();
        if (id.contains("FURNACE") || id.contains("SMELT") || id.contains("OVEN")
                || id.contains("FORGE") || id.contains("KILN") || id.contains("HEATER")
                || id.contains("FREEZER") || id.contains("FOUNDRY")) return "furnace";
        if (id.contains("GRIND") || id.contains("CRUSH") || id.contains("MILL")
                || id.contains("PULVER") || id.contains("CRUSHER") || id.contains("PRESS")
                || id.contains("COMPACT") || id.contains("EXTRACT") || id.contains("QUARRY")
                || id.contains("MINER") || id.contains("DRILL") || id.contains("SAW")) return "industrial";
        if (id.contains("CRAFT") || id.contains("ASSEMBL") || id.contains("CONSTRUCT")
                || id.contains("FABRICAT") || id.contains("WORKBENCH") || id.contains("BUILDER")) return "crafter";
        if (id.contains("GENERATOR") || id.contains("SOLAR") || id.contains("REACTOR")
                || id.contains("CAPACITOR") || id.contains("BATTERY") || id.contains("TURBINE")
                || id.contains("POWER") || id.contains("ENERGY")) return "energy";
        if (id.contains("ENCHANT") || id.contains("MAGIC") || id.contains("ALTAR")
                || id.contains("RITUAL") || id.contains("SPELL") || id.contains("ARCANE")
                || id.contains("INFUSER") || id.contains("WAND") || id.contains("STAVE")) return "magic";
        return "machine";
    }

    private static ItemStack named(ItemStack stack, String legacyName) {
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(legacyName));
        return stack;
    }
}
