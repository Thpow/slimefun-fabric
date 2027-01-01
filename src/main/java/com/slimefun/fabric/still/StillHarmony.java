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
    public static final int PART_WATER_STONE = 2;
    public static final int PART_EMPTINESS = 3;
    public static final int PART_BALANCE = 4;
    public static final int PART_LEVELS = 5;
    public static final int PART_LIGHT = 6;
    public static final int PART_CHARACTER = 7;
    public static final int PART_QUIET = 8;
    public static final int PART_CRAFT = 9;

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
        // measure against the consecrated tier — tiers 2-4 share the bronze
        // bell core, so the core alone cannot say which sanctuary this is
        int consecratedTier = state.getIntOr("tier", 0);
        if (consecratedTier > 0) {
            StillData.load();
            var actual = StillData.sanctuaries.get(consecratedTier);
            if (actual != null) {
                def = actual;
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
        int tendStreak = storage.still(player.getUUID()).getIntOr("tendStreak", 0);
        Survey survey = survey(level, pos, def, storage);
        if (survey == null) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§7Walk the whole garden first."), true);
            return;
        }
        int[] parts = new int[10];
        parts[PART_PALETTE] = survey.palette;
        parts[PART_LIVING] = survey.living;
        parts[PART_WATER_STONE] = survey.waterStone;
        parts[PART_EMPTINESS] = survey.emptiness;
        parts[PART_BALANCE] = survey.balance;
        parts[PART_LEVELS] = survey.levels;
        parts[PART_LIGHT] = survey.light;
        parts[PART_CHARACTER] = survey.character;
        parts[PART_QUIET] = survey.quiet;
        parts[PART_CRAFT] = survey.craft;
        var list = new net.minecraft.nbt.ListTag();
        for (int p : parts) {
            list.add(net.minecraft.nbt.IntTag.valueOf(p));
        }
        state.put("harmonyParts", list);
        // harmony sums all ten parts on the 0-1000 scale
        parts[PART_CRAFT] = Math.min(100, parts[PART_CRAFT] + Math.min(30, tendStreak));
        int measured = 0;
        for (int p : parts) {
            measured += p;
        }
        state.putInt("harmony", Math.min(1000, measured));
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

    static final class Survey {
        int palette;
        int living;
        int waterStone;
        int emptiness;
        int balance;
        int levels;
        int light;
        int character;
        public int quiet;
        int craft;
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
        // per-column surface data for parts 3, 5, 6, 7, 8
        Map<Long, String> surfaceFamily = new HashMap<>();
        Map<Long, Integer> surfaceY = new HashMap<>();
        Map<Long, String> surfaceBlock = new HashMap<>();
        List<BlockPos> lightPositions = new ArrayList<>();
        int waterColumns = 0;
        boolean fallingWater = false;
        for (int x = core.getX() - r; x <= core.getX() + r; x++) {
            for (int z = core.getZ() - r; z <= core.getZ() + r; z++) {
                double dx = x - core.getX();
                double dz = z - core.getZ();
                if (dx * dx + dz * dz > (r + 0.5) * (r + 0.5)) {
                    continue;
                }
                columns++;
                long columnKey = columnKey(x - core.getX(), z - core.getZ());
                boolean surfaceFound = false;
                boolean columnHasWater = false;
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
                    String family = familyOf(id);
                    familyHist.merge(family, 1, Integer::sum);
                    if (StillData.livingVanilla.contains(id)) {
                        species.add("v:" + id);
                    }
                    if ("lantern".equals(family)) {
                        lightPositions.add(pos.immutable());
                    }
                    if ("water".equals(family)) {
                        columnHasWater = true;
                        // falling water: a water column with air or non-water far below
                        if (y - 2 >= yBottom
                                && level.getBlockState(new BlockPos(x, y - 2, z)).isAir()
                                && level.getBlockState(new BlockPos(x, y - 1, z)).isAir()) {
                            fallingWater = true;
                        }
                    }
                    if (!surfaceFound) {
                        surfaceFound = true;
                        surfaceFamily.put(columnKey, family);
                        surfaceY.put(columnKey, y);
                        surfaceBlock.put(columnKey, id);
                        if (StillData.emptinessFamilies.contains(family)) {
                            openColumns++;
                        }
                    }
                }
                if (columnHasWater) {
                    waterColumns++;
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
        survey.waterStone = waterStoneScore(waterColumns, columns, fallingWater, surfaceFamily);
        survey.balance = balanceScore(surfaceFamily, core);
        survey.levels = levelsScore(surfaceY);
        survey.light = lightScore(lightPositions, columns);
        survey.character = characterScore(surfaceBlock, surfaceFamily);
        survey.craft = craftScore(storage, dim, core, r, core);
        survey.sampleHash = sampleHash(level, core);
        return survey;
    }

    static long columnKey(int dx, int dz) {
        return ((long) (dx + 64) << 8) | (long) (dz + 64);
    }

    /** Part 3: water surface 5-25% of the disc, at least one falling water column,
     *  at least three stone groupings of odd count. Banded. The grouping count is
     *  approximated over a coarse 2x2 grid (documented deviation). */
    static int waterStoneScore(int waterColumns, int columns, boolean fallingWater,
            Map<Long, String> surfaceFamily) {
        double share = columns == 0 ? 0 : (double) waterColumns / columns;
        int score = invertedU(share, 0.05, 0.25, 0.0, 0.5);
        if (!fallingWater) {
            score = Math.min(score, 60);
        }
        // stone groupings on a coarse grid, odd-count groups only
        Map<Long, Integer> gridCounts = new HashMap<>();
        for (var entry : surfaceFamily.entrySet()) {
            if (!"stone".equals(entry.getValue())) {
                continue;
            }
            long key = entry.getKey();
            int dx = (int) (key >> 8) - 64;
            int dz = (int) (key & 0xff) - 64;
            long grid = ((long) ((dx >> 1) + 32) << 8) | (long) ((dz >> 1) + 32);
            gridCounts.merge(grid, 1, Integer::sum);
        }
        long oddGroups = gridCounts.values().stream().filter(c -> c % 2 == 1).count();
        if (oddGroups < 3) {
            score = Math.min(score, (int) (score * (0.4 + 0.2 * oddGroups)));
        }
        return score;
    }

    /** Part 5: best of mirror symmetry on either axis or 4-fold rotational
     *  symmetry of the surface families, or asymmetric balance (mass centroid
     *  within 15% of core radius while mirror symmetry is under 0.5). */
    static int balanceScore(Map<Long, String> surfaceFamily, BlockPos core) {
        if (surfaceFamily.size() < 9) {
            return 0;
        }
        int total = 0;
        int mirrorX = 0;
        int mirrorZ = 0;
        int rotational = 0;
        double massX = 0;
        double massZ = 0;
        int mass = 0;
        for (var entry : surfaceFamily.entrySet()) {
            long key = entry.getKey();
            int dx = (int) (key >> 8) - 64;
            int dz = (int) (key & 0xff) - 64;
            String family = entry.getValue();
            total++;
            massX += dx;
            massZ += dz;
            mass++;
            String mx = surfaceFamily.get(columnKey(-dx, dz));
            if (mx != null && mx.equals(family)) {
                mirrorX++;
            }
            String mz = surfaceFamily.get(columnKey(dx, -dz));
            if (mz != null && mz.equals(family)) {
                mirrorZ++;
            }
            String rot = surfaceFamily.get(columnKey(dz, -dx));
            if (rot != null && rot.equals(family)) {
                rotational++;
            }
        }
        double symX = (double) mirrorX / total;
        double symZ = (double) mirrorZ / total;
        double rot4 = (double) rotational / total;
        double best = Math.max(Math.max(symX, symZ), rot4);
        double centroid = Math.sqrt(massX * massX + massZ * massZ) / mass;
        double radius = Math.sqrt(total / Math.PI);
        if (best < 0.5 && centroid <= 0.15 * radius) {
            best = Math.max(best, 0.7); // asymmetric balance
        }
        return (int) Math.round(100 * Math.min(1.0, best * 1.4));
    }

    /** Part 6: distinct terrace heights, 3-7 ideal, banded. */
    static int levelsScore(Map<Long, Integer> surfaceY) {
        if (surfaceY.isEmpty()) {
            return 0;
        }
        Set<Integer> heights = new HashSet<>(surfaceY.values());
        int distinct = heights.size();
        double mean = surfaceY.values().stream().mapToInt(Integer::intValue).average().orElse(0);
        double variance = surfaceY.values().stream()
                .mapToDouble(y -> (y - mean) * (y - mean)).average().orElse(0);
        // gentle variance only: wild cliffs are not terraces
        double gentleness = variance <= 9 ? 1.0 : Math.max(0.2, 1.0 - (variance - 9) / 30.0);
        int band;
        if (distinct >= 3 && distinct <= 7) {
            band = 100;
        } else if (distinct < 3) {
            band = distinct * 30;
        } else {
            band = Math.max(20, 100 - (distinct - 7) * 12);
        }
        return (int) Math.round(band * gentleness);
    }

    /** Part 7: lanterns at 5-9 block spacing. Approximated as coverage density:
     *  one light per ~49 columns is spacing 7; scored banded 0.5x-1.5x of ideal,
     *  needing at least three fixtures (documented simplification). */
    static int lightScore(List<BlockPos> lightPositions, int columns) {
        if (lightPositions.size() < 3) {
            return lightPositions.size() * 10;
        }
        double ideal = Math.max(1.0, columns / 49.0);
        double ratio = lightPositions.size() / ideal;
        return invertedU(ratio, 0.5, 1.5, 0.1, 2.5);
    }

    /** Part 8: summed story vectors of surface blocks — reward the ELEMENTAL,
     *  CELESTIAL and PHILOSOPHICAL share, punish MECHANICAL. Linear. */
    static int characterScore(Map<Long, String> surfaceBlock, Map<Long, String> surfaceFamily) {
        long good = 0;
        long bad = 0;
        long total = 0;
        for (String id : surfaceBlock.values()) {
            int[] vector = storyVector(id);
            if (vector == null) {
                continue;
            }
            int sum = 0;
            for (int v : vector) {
                sum += v;
            }
            if (sum == 0) {
                continue;
            }
            total += sum;
            good += vector[0] + vector[6] + vector[8];
            bad += vector[1];
        }
        if (total == 0) {
            return 30; // no data reads as neutral-low
        }
        double share = (double) (good - bad) / total;
        return (int) Math.round(Math.max(0, Math.min(100, 50 + share * 50)));
    }

    private static Map<String, int[]> shardCache;

    static int[] storyVector(String blockId) {
        if (shardCache == null) {
            shardCache = new HashMap<>();
            try (var stream = StillHarmony.class.getResourceAsStream(
                    "/slimefun/crystamaehistoria_block_shards.json")) {
                if (stream != null) {
                    var root = com.google.gson.JsonParser.parseString(
                            new String(stream.readAllBytes())).getAsJsonObject();
                    for (var entry : root.entrySet()) {
                        var arr = entry.getValue().getAsJsonArray();
                        int[] vector = new int[9];
                        for (int i = 0; i < Math.min(9, arr.size()); i++) {
                            vector[i] = arr.get(i).getAsInt();
                        }
                        shardCache.put(entry.getKey(), vector);
                    }
                }
            } catch (java.io.IOException ignored) {
                // missing shard data reads as no vectors — part 8 neutral
            }
            for (var entry : StillData.storySupplement.entrySet()) {
                shardCache.putIfAbsent(entry.getKey(), entry.getValue());
            }
        }
        return shardCache.get(blockId);
    }

    /** Part 10: distinct fixture types placed in range, 7 points each up to 70,
     *  plus tendStreak one point per day capped at 30 (documented scaling — the
     *  design leaves the fixture weight unspecified). */
    static int craftScore(SlimefunStorage storage, String dim, BlockPos core, int r,
            BlockPos corePos) {
        Set<String> fixtureTypes = new HashSet<>();
        for (Map.Entry<String, String> e : storage.blockMap().entrySet()) {
            String id = e.getValue();
            if (id.startsWith("STILL_") && inRange(e.getKey(), dim, core, r)) {
                fixtureTypes.add(id.replaceAll("_\\d+$", ""));
            }
        }
        return Math.min(70, fixtureTypes.size() * 7) + 0; // streak added by caller path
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
