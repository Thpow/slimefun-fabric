package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Garden survey: parts 1 (palette), 2 (living things), 4 (emptiness) and 9 (quiet)
 * for slice 2. Runs only when the survey scroll is used on a consecrated core, at
 * most once per 10 real minutes per sanctuary; the result is cached in the core's
 * machineState.
 *
 * Deviation from the design: blocks are read directly in one synchronous pass
 * instead of walking chunk-section palettes. At the tier-1 radius this is a few
 * thousand reads; the palette optimisation lands with the larger tiers.
 */
public final class StillHarmony {

    private StillHarmony() {}

    private static final long SURVEY_COOLDOWN_MS = 10 * 60 * 1000L;

    /** part indices in harmonyParts */
    public static final int PART_PALETTE = 0;
    public static final int PART_LIVING = 1;
    public static final int PART_EMPTINESS = 3;
    public static final int PART_QUIET = 8;

    /** Survey-scroll use on a sanctuary core block. */
    public static void surveyOnUse(ServerPlayer player, BlockPos pos, String coreId) {
        StillData.SanctuaryDef def = StillSanctuary.byCore(coreId);
        if (def == null) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§7This is not a sanctuary core."), true);
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = player.level().dimension().identifier().toString();
        String key = StillSanctuary.keyOf(dim, pos);
        var state = storage.machineState(key);
        if (!state.getBooleanOr("consecrated", false)) {
            // first use of the scroll on a valid skeleton consecrates the seat
            String result = StillSanctuary.consecrate(player, pos, def);
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(result));
            if (!result.startsWith("§6")) {
                return;
            }
        }
        long now = System.currentTimeMillis();
        long surveyedAt = state.getLongOr("surveyedAt", 0L);
        if (now - surveyedAt < SURVEY_COOLDOWN_MS && surveyedAt != 0) {
            StillMenu.openSurvey(player, state);
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        Survey survey = survey(level, pos, def, storage);
        if (survey == null) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§7Walk the whole garden first."), true);
            return;
        }
        int[] parts = new int[10];
        parts[PART_PALETTE] = survey.palette;
        parts[PART_LIVING] = survey.living;
        parts[PART_EMPTINESS] = survey.emptiness;
        parts[PART_QUIET] = survey.quiet;
        var list = new net.minecraft.nbt.ListTag();
        for (int p : parts) {
            list.add(net.minecraft.nbt.IntTag.valueOf(p));
        }
        state.put("harmonyParts", list);
        // harmony sums the measured parts, rescaled to 0-1000 over their share of
        // the ten-part scale (slice 2 measures 4 of 10 parts)
        int measured = survey.palette + survey.living + survey.emptiness + survey.quiet;
        state.putInt("harmony", Math.min(1000, measured * 1000 / 400));
        state.putLong("surveyedAt", now);
        state.putInt("paletteHash", survey.sampleHash);
        var ids = new net.minecraft.nbt.ListTag();
        for (BlockPos sample : samplePositions(pos)) {
            ids.add(net.minecraft.nbt.IntTag.valueOf(
                    BuiltInRegistries.BLOCK.getId(level.getBlockState(sample).getBlock())));
        }
        state.put("sampleIds", ids);
        state.putBoolean("disturbed", false);
        storage.touchMachines();
        StillMenu.openSurvey(player, state);
    }

    private static final class Survey {
        int palette;
        int living;
        int emptiness;
        int quiet;
        int sampleHash;
    }

    /** Runs the four-pass survey; null when chunks in range are unloaded. */
    static Survey survey(ServerLevel level, BlockPos core, StillData.SanctuaryDef def,
            SlimefunStorage storage) {
        int r = def.radius();
        // refuse when any chunk in range is unloaded — never load or generate
        int cminX = (core.getX() - r) >> 4;
        int cmaxX = (core.getX() + r) >> 4;
        int cminZ = (core.getZ() - r) >> 4;
        int cmaxZ = (core.getZ() + r) >> 4;
        for (int cx = cminX; cx <= cmaxX; cx++) {
            for (int cz = cminZ; cz <= cmaxZ; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    return null;
                }
            }
        }
        Survey survey = new Survey();
        Map<String, Integer> familyHist = new HashMap<>();
        Set<String> species = new HashSet<>();
        int columns = 0;
        int openColumns = 0;
        int mechanical = 0;
        boolean spawnerFound = false;
        int yTop = core.getY() + 24;
        int yBottom = Math.max(level.getMinY(), core.getY() - 8);
        for (int x = core.getX() - r; x <= core.getX() + r; x++) {
            for (int z = core.getZ() - r; z <= core.getZ() + r; z++) {
                double dx = x - core.getX();
                double dz = z - core.getZ();
                if (dx * dx + dz * dz > (r + 0.5) * (r + 0.5)) {
                    continue;
                }
                columns++;
                // column pass: scan down for the surface, count families on the way
                boolean surfaceFound = false;
                for (int y = Math.min(yTop, level.getMaxY() - 1); y >= yBottom; y--) {
                    var pos = new BlockPos(x, y, z);
                    var state = level.getBlockState(pos);
                    if (state.isAir()) {
                        continue;
                    }
                    var block = state.getBlock();
                    String id = BuiltInRegistries.BLOCK.getKey(block).getPath()
                            .toUpperCase(java.util.Locale.ROOT);
                    if (block == Blocks.SPAWNER) {
                        spawnerFound = true;
                    }
                    if (StillData.mechanicalBlocks.contains(id)) {
                        mechanical++;
                    }
                    familyHist.merge(familyOf(id), 1, Integer::sum);
                    if (StillData.livingVanilla.contains(id)) {
                        species.add("v:" + id);
                    }
                    if (!surfaceFound) {
                        surfaceFound = true;
                        if (StillData.emptinessFamilies.contains(familyOf(id))) {
                            openColumns++;
                        }
                    }
                }
            }
        }
        survey.palette = paletteScore(familyHist);
        // living: vanilla species + tracked sf plants in range
        String dim = level.dimension().identifier().toString();
        int sfPlants = 0;
        for (Map.Entry<String, String> e : storage.blockMap().entrySet()) {
            String id = e.getValue();
            boolean plant = false;
            for (String prefix : StillData.livingSfPrefixes) {
                if (id.startsWith(prefix)) {
                    plant = true;
                    break;
                }
            }
            if (!plant) {
                for (String suffix : StillData.livingSfSuffixes) {
                    if (id.endsWith(suffix)) {
                        plant = true;
                        break;
                    }
                }
            }
            if (plant && inRange(e.getKey(), dim, core, r)) {
                species.add("sf:" + id);
                sfPlants++;
            }
        }
        survey.living = (int) Math.min(100, Math.round(Math.sqrt(species.size() / 24.0) * 100));
        double share = columns == 0 ? 0 : (double) openColumns / columns;
        survey.emptiness = invertedU(share, 0.35, 0.55, 0.15, 0.85);
        survey.quiet = quietScore(level, core, r, dim, storage, mechanical, spawnerFound);
        survey.sampleHash = sampleHash(level, core);
        return survey;
    }

    static String familyOf(String blockId) {
        return StillData.families.getOrDefault(blockId, "misc");
    }

    static boolean inRange(String key, String dim, BlockPos core, int radius) {
        String[] parts = key.split(";");
        if (parts.length != 4 || !parts[0].equals(dim)) {
            return false;
        }
        try {
            double dx = Integer.parseInt(parts[1]) - core.getX();
            double dz = Integer.parseInt(parts[3]) - core.getZ();
            return dx * dx + dz * dz <= (radius + 0.5) * (radius + 0.5);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Inverted U over distinct family count: peaks at 10-18, falls off above 26. */
    static int paletteScore(Map<String, Integer> hist) {
        hist.remove("misc");
        int families = hist.size();
        // evenness: entropy relative to the uniform maximum — a monoculture of one
        // dominant family reads lower than a balanced mix of the same count
        double total = hist.values().stream().mapToDouble(Integer::doubleValue).sum();
        double entropy = 0;
        for (int count : hist.values()) {
            double p = count / total;
            entropy -= p * (Math.log(p) / Math.log(2));
        }
        double evenness = families <= 1 ? 0 : entropy / (Math.log(families) / Math.log(2));
        double band;
        if (families < 10) {
            band = families / 10.0;
        } else if (families <= 18) {
            band = 1.0;
        } else if (families <= 26) {
            band = 1.0 - (families - 18) / 16.0;
        } else {
            band = Math.max(0, 0.5 - (families - 26) / 20.0);
        }
        return (int) Math.round(100 * band * Math.max(0.3, evenness));
    }

    /** Inverted U band scorer: full inside [peakLo, peakHi], linear falloff to zero
     *  at [zeroLo, zeroHi] outside it. */
    static int invertedU(double value, double peakLo, double peakHi, double zeroLo, double zeroHi) {
        if (value >= peakLo && value <= peakHi) {
            return 100;
        }
        if (value < peakLo) {
            return (int) Math.round(100 * Math.max(0, (value - zeroLo) / (peakLo - zeroLo)));
        }
        return (int) Math.round(100 * Math.max(0, (zeroHi - value) / (zeroHi - peakHi)));
    }

    static int quietScore(ServerLevel level, BlockPos core, int r, String dim,
            SlimefunStorage storage, int mechanical, boolean spawnerFound) {
        // zeroing: chunk loader, spawner or mob simulation in range zeroes the part
        if (spawnerFound) {
            return 0;
        }
        int electric = 0;
        int androids = 0;
        for (String zeroing : StillData.zeroingIds) {
            for (String key : storage.keysWithId(zeroing)) {
                if (inRange(key, dim, core, r)) {
                    return 0;
                }
            }
        }
        for (Map.Entry<String, String> e : storage.blockMap().entrySet()) {
            if (!inRange(e.getKey(), dim, core, r)) {
                continue;
            }
            String id = e.getValue();
            if (id.startsWith("PROGRAMMABLE_ANDROID")) {
                androids++;
            } else if (Electric.machine(id) != null || Electric.generator(id) != null) {
                electric++;
            }
        }
        AABB box = new AABB(core).inflate(r, 16, r);
        int hostiles = level.getEntitiesOfClass(Monster.class, box).size();
        int items = level.getEntitiesOfClass(ItemEntity.class, box).size();
        int score = 100 - electric * StillData.electricPenalty
                - androids * StillData.androidPenalty
                - mechanical * StillData.mechanicalPenalty
                - hostiles * StillData.hostilePenalty
                - items * StillData.itemPenalty;
        return Math.max(0, score);
    }

    /** 48 fixed pseudo-random sample positions seeded by the core position. */
    static List<BlockPos> samplePositions(BlockPos core) {
        var random = new java.util.Random(core.asLong());
        List<BlockPos> out = new ArrayList<>();
        for (int i = 0; i < 48; i++) {
            out.add(core.offset(random.nextInt(17) - 8, random.nextInt(33) - 8,
                    random.nextInt(17) - 8));
        }
        return out;
    }

    static int sampleHash(ServerLevel level, BlockPos core) {
        int hash = 1;
        for (BlockPos pos : samplePositions(core)) {
            var state = level.getBlockState(pos);
            hash = 31 * hash + BuiltInRegistries.BLOCK.getKey(state.getBlock()).hashCode();
        }
        return hash;
    }

    /**
     * Staleness guard at practice start: when more than a quarter of the samples
     * differ from the survey hash the sanctuary is disturbed and harmony drops to
     * the floor until the next survey.
     */
    public static void checkDisturbed(ServerLevel level, BlockPos core, String key,
            SlimefunStorage storage) {
        var state = storage.machineStateOrNull(key);
        if (state == null || !state.getBooleanOr("consecrated", false)) {
            return;
        }
        int stored = state.getIntOr("paletteHash", 0);
        if (stored == 0) {
            return;
        }
        int mismatches = 0;
        var positions = samplePositions(core);
        var idsTag = state.getListOrEmpty("sampleIds");
        if (idsTag.isEmpty()) {
            return;
        }
        for (int i = 0; i < positions.size() && i < idsTag.size(); i++) {
            var state1 = level.getBlockState(positions.get(i));
            int id = BuiltInRegistries.BLOCK.getId(state1.getBlock());
            if (idsTag.get(i).asInt().orElse(-1) != id) {
                mismatches++;
            }
        }
        boolean disturbed = mismatches > positions.size() / 4;
        if (disturbed != state.getBooleanOr("disturbed", false)) {
            state.putBoolean("disturbed", disturbed);
            storage.touchMachines();
        }
    }

    /** Effective harmony score honouring the disturbed floor. */
    public static int effectiveHarmony(net.minecraft.nbt.CompoundTag coreState) {
        if (coreState.getBooleanOr("disturbed", false)) {
            return 250;
        }
        return coreState.getIntOr("harmony", 0);
    }
}
