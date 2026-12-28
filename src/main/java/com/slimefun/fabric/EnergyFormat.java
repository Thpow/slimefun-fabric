package com.slimefun.fabric;

/**
 * Horizons 64-bit energy display: compact k/M/G/T unit suffixes for lore,
 * holograms and GUI readouts. Values below 1000 render plain; larger values
 * render with one decimal at the largest unit that keeps the significand
 * under 1000 (e.g. 1530 -> "1.5k", 2_500_000_000 -> "2.5G").
 */
public final class EnergyFormat {

    private static final String[] UNITS = {"", "k", "M", "G", "T", "P", "E"};

    private EnergyFormat() {
    }

    public static String format(long joules) {
        long abs = Math.abs(joules);
        if (abs < 1000) {
            return Long.toString(joules);
        }
        int unit = 0;
        double value = joules;
        while (Math.abs(value) >= 1000 && unit < UNITS.length - 1) {
            value /= 1000.0;
            unit++;
        }
        // one decimal, dropping a trailing ".0" so exact thousands read "5k"
        String number = java.math.BigDecimal.valueOf(value)
                .setScale(1, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
        return number + UNITS[unit];
    }
}
