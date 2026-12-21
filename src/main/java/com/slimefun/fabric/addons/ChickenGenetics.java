package com.slimefun.fabric.addons;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Upstream-faithful GeneticChickengineering DNA model. A serialized state is
 * the upstream seven-digit string: six gene states (0 = homozygous recessive,
 * 1 = heterozygous, 3 = homozygous dominant) followed by the learned flag.
 */
final class ChickenGenetics {

    static final char[] ALLELES = {'b', 'c', 'd', 'f', 's', 'w'};

    /** ChickenTypes typing index -> upstream product key. */
    static final String[] TYPE_KEYS = {
        "NETHERITE", "DIAMOND", "END_STONE", "BLACKSTONE", "PRISMARINE_CRYSTALS",
        "SOUL_SOIL", "SHROOMLIGHT", "GOLD", "PRISMARINE_SHARD", "BLAZE_ROD",
        "QUARTZ", "NETHERRACK", "SOUL_SAND", "GLASS", "LAPIS", "COAL",
        "EXPERIENCE", "GHAST_TEAR", "BASALT", "IRON", "ENDER_PEARL", "IRON_DUST",
        "GOLD_DUST", "STRING", "PHANTOM_MEMBRANE", "SILVER_DUST", "ZINC_DUST",
        "LEATHER", "CAKE", "SUGAR", "SPONGE", "BONE", "EMERALD", "SULFATE",
        "CRYING_OBSIDIAN", "OBSIDIAN", "NETHER_WART", "COPPER_DUST",
        "MAGNESIUM_DUST", "DIORITE", "MAGMA_CREAM", "LAVA", "TIN_DUST",
        "ANDESITE", "SNOWBALL", "GRAVEL", "ICE", "COBBLESTONE", "GLOWSTONE_DUST",
        "REDSTONE", "CACTUS", "GRANITE", "ALUMINUM_DUST", "CLAY", "OAK_LOG",
        "DIRT", "LEAD_DUST", "GUNPOWDER", "KELP", "FLINT", "SLIME_BALL", "SAND",
        "WATER", "FEATHER"
    };

    private static final int MAX_MUTATION = 2;
    private static final int MUTATION_RATE = 30;

    private ChickenGenetics() {}

    /** Upstream DNA(): exactly max-mutation distinct candidate loci, each with
     *  a mutation-rate percent chance of becoming heterozygous. */
    static String randomState() {
        int[] mutations = ThreadLocalRandom.current().ints(0, 6)
                .distinct().limit(MAX_MUTATION).toArray();
        int[] state = new int[7];
        for (int i = 0; i < 6; i++) {
            state[i] = 3;
        }
        for (int mutation : mutations) {
            if (ThreadLocalRandom.current().nextInt(100) < MUTATION_RATE) {
                state[mutation] = 1;
            }
        }
        return encode(state, false);
    }

    static boolean validState(String state) {
        if (state == null || state.length() != 7) {
            return false;
        }
        for (int i = 0; i < 6; i++) {
            int gene = digit(state, i);
            if (gene != 0 && gene != 1 && gene != 3) {
                return false;
            }
        }
        int learned = digit(state, 6);
        return learned == 0 || learned == 1;
    }

    static String stateFromNotation(String notation, boolean learned) {
        if (!validNotation(notation)) {
            return null;
        }
        int[] state = new int[7];
        for (int locus = 0; locus < 6; locus++) {
            boolean first = Character.isUpperCase(notation.charAt(locus * 2));
            boolean second = Character.isUpperCase(notation.charAt(locus * 2 + 1));
            state[locus] = first && second ? 3 : first || second ? 1 : 0;
        }
        return encode(state, learned);
    }

    static boolean validNotation(String notation) {
        if (notation == null || notation.length() != 12) {
            return false;
        }
        for (int locus = 0; locus < 6; locus++) {
            char allele = ALLELES[locus];
            if (Character.toLowerCase(notation.charAt(locus * 2)) != allele
                    || Character.toLowerCase(notation.charAt(locus * 2 + 1)) != allele) {
                return false;
            }
        }
        return true;
    }

    static String notation(String state) {
        if (!validState(state)) {
            return "";
        }
        StringBuilder out = new StringBuilder(12);
        for (int locus = 0; locus < 6; locus++) {
            int gene = digit(state, locus);
            if (gene == 3) {
                out.append(Character.toUpperCase(ALLELES[locus]))
                        .append(Character.toUpperCase(ALLELES[locus]));
            } else if (gene == 1) {
                out.append(Character.toUpperCase(ALLELES[locus])).append(ALLELES[locus]);
            } else {
                out.append(ALLELES[locus]).append(ALLELES[locus]);
            }
        }
        return out.toString();
    }

    static String learn(String state) {
        return validState(state) ? state.substring(0, 6) + '1' : state;
    }

    static boolean learned(String state) {
        return validState(state) && digit(state, 6) == 1;
    }

    /** Upstream DNA(parent1.split(), parent2.split()): one random allele from
     *  each parent at every locus; alleles are canonically sorted uppercase first. */
    static String breed(String first, String second) {
        if (!validState(first) || !validState(second)) {
            return null;
        }
        int[] child = new int[7];
        for (int locus = 0; locus < 6; locus++) {
            char a = alleleAt(first, locus, ThreadLocalRandom.current().nextInt(2));
            char b = alleleAt(second, locus, ThreadLocalRandom.current().nextInt(2));
            boolean upperFirst = Character.isUpperCase(a);
            boolean upperSecond = Character.isUpperCase(b);
            child[locus] = upperFirst && upperSecond ? 3 : upperFirst || upperSecond ? 1 : 0;
        }
        return encode(child, false);
    }

    /** A deterministic testing/admin helper mirroring DNA(int typing). */
    static String stateForTyping(int typing) {
        int[] state = new int[7];
        for (int i = 0; i < 6; i++) {
            state[i] = ((typing >> (5 - i)) & 1) == 1 ? 3 : 0;
        }
        return encode(state, true);
    }

    static int typing(String state) {
        if (!validState(state)) {
            return 0;
        }
        int out = 0;
        for (int i = 0; i < 6; i++) {
            if (digit(state, i) > 0) {
                out |= 1 << (5 - i);
            }
        }
        return out;
    }

    /** Number of homozygous-recessive pairs. */
    static int tier(String state) {
        int out = 0;
        if (!validState(state)) {
            return out;
        }
        for (int i = 0; i < 6; i++) {
            if (digit(state, i) == 0) {
                out++;
            }
        }
        return out;
    }

    /** Number of homozygous-dominant pairs (upstream getDNAStrength). */
    static int strength(String state) {
        int out = 0;
        if (!validState(state)) {
            return out;
        }
        for (int i = 0; i < 6; i++) {
            if (digit(state, i) == 3) {
                out++;
            }
        }
        return out;
    }

    static String displayName(int typing) {
        if (typing < 0 || typing >= TYPE_KEYS.length) {
            return "Unknown";
        }
        String[] words = TYPE_KEYS[typing].toLowerCase(java.util.Locale.ROOT).split("_");
        StringBuilder out = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    private static char alleleAt(String state, int locus, int allele) {
        int gene = digit(state, locus);
        if (gene == 3) {
            return Character.toUpperCase(ALLELES[locus]);
        }
        if (gene == 0) {
            return ALLELES[locus];
        }
        return allele == 0 ? Character.toUpperCase(ALLELES[locus]) : ALLELES[locus];
    }

    private static String encode(int[] state, boolean learned) {
        StringBuilder out = new StringBuilder(7);
        for (int i = 0; i < 6; i++) {
            out.append(state[i]);
        }
        out.append(learned ? '1' : '0');
        return out.toString();
    }

    private static int digit(String state, int index) {
        return state.charAt(index) - '0';
    }
}
