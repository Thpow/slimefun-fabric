package com.slimefun.fabric;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Per-unit TranscEndence machines. State is stored in SlimefunStorage so it
 * survives restarts and remains independent of vanilla client data. */
public final class TranscendenceMachines {
    public static final int OSCILLATOR_CHARGE = 128;
    public static final int ANNIHILATOR_CHARGE = 256;
    public static final int CYCLER_CHARGE = 256;
    public static final int STABILIZER_CHARGE = 256;
    public static final int OVERLOADER_CHARGE = 1024;
    public static final int OVERLOADER_CAPACITY = 2048;
    public static final int ZOT_CHARGE = 1000;

    private TranscendenceMachines() {}

    public static String key(ServerLevel level, BlockPos pos) {
        return "transcendence:machine:" + level.dimension().identifier() + ":"
                + pos.getX() + ":" + pos.getY() + ":" + pos.getZ();
    }

    /** Oscillator’s uniqueTick runs every 10 ticks; work occurs once per 10
     * unique ticks, in the End, at 128 J per quirp. */
    public static ItemStack oscillatorTick(int phase, int charge, ItemStack polarizer,
            java.util.Random random) {
        if (phase % 100 != 0 || charge < OSCILLATOR_CHARGE) return ItemStack.EMPTY;
        int roll = random.nextInt(100);
        boolean vertical = "VERTICAL_POLARIZER".equals(SlimefunItems.idOf(polarizer));
        boolean horizontal = "HORIZONTAL_POLARIZER".equals(SlimefunItems.idOf(polarizer));
        int high = 40; // TranscEndence default config highchance
        String id;
        if (vertical) id = roll < high ? "QUIRP_UP" : roll < 2 * high ? "QUIRP_DOWN"
                : roll < 50 ? "QUIRP_LEFT" : "QUIRP_RIGHT";
        else if (horizontal) id = roll < 50 - high ? "QUIRP_UP" : roll < 100 - 2 * high
                ? "QUIRP_DOWN" : roll < 100 - high ? "QUIRP_LEFT" : "QUIRP_RIGHT";
        else id = roll < 25 ? "QUIRP_UP" : roll < 50 ? "QUIRP_DOWN"
                : roll < 75 ? "QUIRP_LEFT" : "QUIRP_RIGHT";
        return SlimefunItems.stack(id);
    }

    public static ItemStack oscillatorTick(int phase, int charge, ItemStack polarizer,
            java.util.random.RandomGenerator random) {
        return oscillatorTick(phase, charge, polarizer, new java.util.Random() {
            @Override public int nextInt(int bound) { return random.nextInt(bound); }
        });
    }

    public static int oscillatorNextPhase(int phase) {
        return phase <= 1 ? 10 : phase - 1;
    }

    /** AContainer machines take one 0.5-second machine tick per recipe; the
     * upstream speed is 1 and energy is paid once per active processing tick. */
    public static ItemStack process(String machine, ItemStack first, ItemStack second,
            int availableCharge) {
        int cost = switch (machine) {
            case "QUIRP_ANNIHILATOR", "QUIRP_CYCLER", "STABILIZER" -> 256;
            default -> throw new IllegalArgumentException("Unknown machine " + machine);
        };
        if (availableCharge < cost || first.isEmpty()) return ItemStack.EMPTY;
        String a = SlimefunItems.idOf(first);
        String b = SlimefunItems.idOf(second);
        String out = switch (machine) {
            case "QUIRP_ANNIHILATOR" -> (("QUIRP_UP".equals(a) && "QUIRP_DOWN".equals(b))
                    || ("QUIRP_DOWN".equals(a) && "QUIRP_UP".equals(b))
                    || ("QUIRP_LEFT".equals(a) && "QUIRP_RIGHT".equals(b))
                    || ("QUIRP_RIGHT".equals(a) && "QUIRP_LEFT".equals(b))) ? "QUIRPCONDENSATE" : null;
            case "QUIRP_CYCLER" -> switch (a) {
                case "QUIRP_UP" -> "QUIRP_RIGHT";
                case "QUIRP_RIGHT" -> "QUIRP_DOWN";
                case "QUIRP_DOWN" -> "QUIRP_LEFT";
                case "QUIRP_LEFT" -> "QUIRP_UP";
                default -> null;
            };
            case "STABILIZER" -> "QUIRPCONDENSATE".equals(b) ? switch (a) {
                case "UNSTABLEINGOT" -> "UNSTABLEINGOT2";
                case "UNSTABLEINGOT2" -> "UNSTABLEINGOT3";
                case "UNSTABLEINGOT3" -> "UNSTABLEINGOT4";
                case "UNSTABLEINGOT4" -> "STABLEINGOT";
                default -> null;
            } : null;
            default -> null;
        };
        return out == null ? ItemStack.EMPTY : SlimefunItems.stack(out);
    }

    /** Overloader consumes one matching-spin input, or sixteen differing-spin
     * inputs, per 1024 J; the final charge turns the zot into its _2 form. */
    public static int overloaderInputCost(String inputSpin, String zotSpin) {
        return inputSpin.equals(zotSpin) ? 1 : 16;
    }

    public static boolean overloaderTick(ServerLevel level, ItemStack zot, ItemStack input,
            int charge) {
        return level.dimension().equals(Level.END) && charge >= OVERLOADER_CHARGE
                && zot.getCount() == 1 && spin(SlimefunItems.idOf(zot)) != null
                && spin(SlimefunItems.idOf(input)) != null;
    }

    public static int zotChargeAfterInput(int currentCharge, int inputCount,
            String inputSpin, String zotSpin) {
        int count = overloaderInputCost(inputSpin, zotSpin);
        return currentCharge < ZOT_CHARGE && inputCount >= count
                ? currentCharge + 1 : currentCharge;
    }

    public static String spin(String item) {
        if (item == null) return null;
        for (String s : List.of("UP", "DOWN", "LEFT", "RIGHT")) {
            if (item.equals("QUIRP_" + s)) return s;
            if (item.equals("ZOT_" + s) || item.equals("ZOT_" + s + "_2")) return s;
        }
        return null;
    }

}
