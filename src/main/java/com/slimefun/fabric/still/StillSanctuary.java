package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * Skeleton constraint solver over tracked fixture blocks. A sanctuary is a core
 * plus tracked fixtures in required geometric relations; validation only touches
 * {@link SlimefunStorage}'s block index, never a volume scan.
 */
public final class StillSanctuary {

    private StillSanctuary() {}

    /** Parses {@code dim;x;y;z}; returns null when the key is in another dimension. */
    public static BlockPos parseKey(String key, String dim) {
        String[] parts = key.split(";");
        if (parts.length != 4 || !parts[0].equals(dim)) {
            return null;
        }
        try {
            return new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                    Integer.parseInt(parts[3]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** True when {@code pos} lies inside the player's current consecrated seat's
     *  horizontal sanctuary radius. This is the ownership boundary shared by
     *  garden passives and wonder placement. */
    public static boolean insideOwnSanctuary(ServerPlayer player, BlockPos pos,
            SlimefunStorage storage) {
        var view = storage.still(player.getUUID());
        String seatKey = view.getStringOr("seat", "");
        if (seatKey.isEmpty()) {
            return false;
        }
        String dim = player.level().dimension().identifier().toString();
        BlockPos seat = parseKey(seatKey, dim);
        var seatState = storage.machineStateOrNull(seatKey);
        if (seat == null || seatState == null || !seatState.getBooleanOr("consecrated", false)) {
            return false;
        }
        int tier = seatState.getIntOr("tier", 0);
        StillData.load();
        var def = StillData.sanctuaries.get(tier);
        int radius = def != null ? def.radius() : 48;
        double dx = pos.getX() - seat.getX();
        double dz = pos.getZ() - seat.getZ();
        return dx * dx + dz * dz <= (radius + 0.5) * (radius + 0.5);
    }

    public static String keyOf(String dim, BlockPos pos) {
        return dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    /** Fixture positions of one id inside the cylinder radius around the core. */
    static List<BlockPos> fixturesInRange(SlimefunStorage storage, String dim,
            BlockPos core, int radius, String fixtureId) {
        List<BlockPos> out = new ArrayList<>();
        for (String key : storage.keysWithId(fixtureId)) {
            String[] parts = key.split(";");
            if (parts.length != 4 || !parts[0].equals(dim)) {
                continue;
            }
            try {
                BlockPos pos = new BlockPos(Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                double dx = pos.getX() - core.getX();
                double dz = pos.getZ() - core.getZ();
                if (dx * dx + dz * dz <= (radius + 0.5) * (radius + 0.5)
                        && Math.abs(pos.getY() - core.getY()) <= 32) {
                    out.add(pos);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public record Validation(boolean ok, List<String> problems) {}

    /** Validates the tier skeleton against the tracked fixtures around the core. */
    public static Validation validate(SlimefunStorage storage, String dim, BlockPos core,
            StillData.SanctuaryDef def) {
        StillData.load();
        List<String> problems = new ArrayList<>();
        // the centroid of the sanctuary is the centre of mass of every fixture in
        // the scan — a lone finial or bell cannot be its own reference point
        List<BlockPos> all = new ArrayList<>();
        Map<String, List<BlockPos>> byType = new HashMap<>();
        for (StillData.SkeletonRule rule : def.skeleton()) {
            List<BlockPos> fixtures = fixturesInRange(storage, dim, core, def.radius(), rule.fixture());
            byType.computeIfAbsent(rule.fixture(), k -> new ArrayList<>()).addAll(fixtures);
            all.addAll(fixtures);
        }
        for (StillData.SkeletonRule rule : def.skeleton()) {
            checkRule(core, rule, byType.getOrDefault(rule.fixture(), List.of()), all, problems);
        }
        return new Validation(problems.isEmpty(), List.copyOf(problems));
    }

    static void checkRule(BlockPos core, StillData.SkeletonRule rule,
            List<BlockPos> fixtures, List<BlockPos> allFixtures, List<String> problems) {
        String label = rule.fixture();
        if (rule.connected()) {
            if (fixtures.size() < rule.minCount()) {
                problems.add(label + ": needs at least " + rule.minCount()
                        + " connected blocks (" + fixtures.size() + " found)");
                return;
            }
            if (!oneComponent(fixtures)) {
                problems.add(label + ": the court must be one connected surface");
            }
            return;
        }
        List<BlockPos> pool = fixtures;
        if (rule.within() > 0) {
            pool = fixtures.stream()
                    .filter(p -> dist2(p, core) <= (rule.within() + 0.5) * (rule.within() + 0.5))
                    .toList();
        }
        int need = rule.count() > 0 ? rule.count() : rule.minCount();
        if (rule.shape() == null && rule.above() == null) {
            if (pool.size() < need) {
                problems.add(label + ": needs " + need + " within reach (" + pool.size() + " found)");
            }
            return;
        }
        if ("square".equals(rule.shape())) {
            if (!formsSquare(pool, rule)) {
                problems.add(label + ": " + need + " must stand in a square"
                        + (rule.sameY() ? " at one height" : "")
                        + (rule.minSide() > 0 ? ", sides at least " + rule.minSide() : ""));
            }
            return;
        }
        if ("ring".equals(rule.shape())) {
            if (!formsRing(pool, need)) {
                problems.add(label + ": " + need + " must stand on one ring");
            }
            return;
        }
        if ("line".equals(rule.shape())) {
            if (!formsLine(pool, need)) {
                problems.add(label + ": " + need + " must stand in a line");
            }
            return;
        }
        if ("centroid".equals(rule.above())) {
            if (!aboveCentroid(pool, allFixtures, core, rule)) {
                problems.add(label + ": must sit at least " + rule.minDy() + " above the centre");
            }
            return;
        }
        if (pool.size() < need) {
            problems.add(label + ": needs " + need + " (" + pool.size() + " found)");
        }
    }

    private static double dist2(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dy = a.getY() - b.getY();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    /** 4+ fixtures containing a square subset: 4 equal sides, 2 equal diagonals,
     *  tolerance 1 block, optionally one shared height. */
    static boolean formsSquare(List<BlockPos> pool, StillData.SkeletonRule rule) {
        int need = rule.count() > 0 ? rule.count() : 4;
        if (pool.size() < need) {
            return false;
        }
        // combinatorial over small pools (fixtures are few by design)
        List<BlockPos> pts = new ArrayList<>(pool);
        int n = pts.size();
        for (int a = 0; a < n; a++) {
            for (int b = a + 1; b < n; b++) {
                for (int c = b + 1; c < n; c++) {
                    for (int d = c + 1; d < n; d++) {
                        List<BlockPos> quad = List.of(pts.get(a), pts.get(b), pts.get(c), pts.get(d));
                        if (isSquare(quad, rule)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private static boolean isSquare(List<BlockPos> quad, StillData.SkeletonRule rule) {
        if (rule.sameY()) {
            int y = quad.get(0).getY();
            for (BlockPos p : quad) {
                if (p.getY() != y) {
                    return false;
                }
            }
        }
        // 6 pairwise distances: 4 sides equal, 2 diagonals equal, diagonal = side * sqrt(2)
        List<Double> d = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            for (int j = i + 1; j < 4; j++) {
                d.add(Math.sqrt(dist2(quad.get(i), quad.get(j))));
            }
        }
        d.sort(Double::compareTo);
        double side = d.get(0);
        if (side < rule.minSide()) {
            return false;
        }
        for (int i = 0; i < 4; i++) {
            if (Math.abs(d.get(i) - side) > 1.0) {
                return false;
            }
        }
        double diag = d.get(4);
        if (Math.abs(d.get(5) - diag) > 1.0) {
            return false;
        }
        return Math.abs(diag - side * Math.sqrt(2)) <= 1.5;
    }

    /** n fixtures on a common circle (equal distance from their centroid, tolerance 1). */
    static boolean formsRing(List<BlockPos> pool, int need) {
        if (pool.size() < need || need < 3) {
            return pool.size() >= need && need < 3;
        }
        double cx = 0, cy = 0, cz = 0;
        List<BlockPos> pts = pool.size() == need ? pool : pool.subList(0, need);
        if (pool.size() != need) {
            // try the whole pool as the ring when more fixtures are present: the
            // centroid test below rejects outliers only loosely; exactness is not
            // required for a ritual garden
            pts = pool;
        }
        for (BlockPos p : pts) {
            cx += p.getX();
            cy += p.getY();
            cz += p.getZ();
        }
        cx /= pts.size();
        cy /= pts.size();
        cz /= pts.size();
        double mean = 0;
        List<Double> dists = new ArrayList<>();
        for (BlockPos p : pts) {
            double dist = Math.sqrt((p.getX() - cx) * (p.getX() - cx) + (p.getZ() - cz) * (p.getZ() - cz));
            dists.add(dist);
            mean += dist;
        }
        mean /= dists.size();
        for (double dist : dists) {
            if (Math.abs(dist - mean) > 1.0) {
                return false;
            }
        }
        return mean >= 2;
    }

    static boolean formsLine(List<BlockPos> pool, int need) {
        if (pool.size() < need) {
            return false;
        }
        // collinear within 1 block of the span line of the two farthest points
        BlockPos a = null, b = null;
        double best = -1;
        for (BlockPos p : pool) {
            for (BlockPos q : pool) {
                double d = dist2(p, q);
                if (d > best) {
                    best = d;
                    a = p;
                    b = q;
                }
            }
        }
        if (a == null) {
            return false;
        }
        int onLine = 0;
        for (BlockPos p : pool) {
            double ap = Math.sqrt(dist2(a, p));
            double ab = Math.sqrt(dist2(a, b));
            double bp = Math.sqrt(dist2(b, p));
            double area2 = Math.abs(ap * ap - ((ap * ap + ab * ab - bp * bp) / (2 * ab)) *
                    ((ap * ap + ab * ab - bp * bp) / (2 * ab)));
            if (area2 <= 1.0) {
                onLine++;
            }
        }
        return onLine >= need;
    }

    static boolean aboveCentroid(List<BlockPos> pool, List<BlockPos> all, BlockPos core,
            StillData.SkeletonRule rule) {
        if (pool.isEmpty()) {
            return false;
        }
        // centre of mass of every fixture in the skeleton scan, fallback to the core
        double cx = core.getX(), cy = core.getY(), cz = core.getZ();
        if (!all.isEmpty()) {
            cx = 0;
            cy = 0;
            cz = 0;
            for (BlockPos p : all) {
                cx += p.getX();
                cy += p.getY();
                cz += p.getZ();
            }
            cx /= all.size();
            cy /= all.size();
            cz /= all.size();
        }
        for (BlockPos p : pool) {
            if (p.getY() >= cy + rule.minDy()
                    && Math.abs(p.getX() - cx) <= 2 && Math.abs(p.getZ() - cz) <= 2) {
                return true;
            }
        }
        return false;
    }

    /** 26-connectivity flood fill — one connected surface. */
    static boolean oneComponent(List<BlockPos> positions) {
        if (positions.isEmpty()) {
            return false;
        }
        Set<BlockPos> remaining = new HashSet<>(positions);
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(positions.get(0));
        remaining.remove(positions.get(0));
        while (!queue.isEmpty()) {
            BlockPos current = queue.removeFirst();
            List<BlockPos> neighbours = new ArrayList<>();
            for (BlockPos p : remaining) {
                if (Math.abs(p.getX() - current.getX()) <= 1
                        && Math.abs(p.getY() - current.getY()) <= 1
                        && Math.abs(p.getZ() - current.getZ()) <= 1) {
                    neighbours.add(p);
                }
            }
            for (BlockPos p : neighbours) {
                remaining.remove(p);
                queue.add(p);
            }
        }
        return remaining.isEmpty();
    }

    /**
     * Consecration: right-clicking the core with the tier's seal validates the
     * skeleton and fixes tier + seat in state. Returns a player-facing result line.
     */
    public static String consecrate(ServerPlayer player, BlockPos corePos,
            StillData.SanctuaryDef def) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = player.level().dimension().identifier().toString();
        Validation validation = validate(storage, dim, corePos, def);
        if (!validation.ok()) {
            return "§7The ground is not ready: §f" + validation.problems().get(0);
        }
        // tier 6 (design 6.2): the Sky Hermitage must be off-world — a Galactifun
        // dimension — or above Y 256 in the End
        if (def.tier() == 6) {
            var planet = com.slimefun.fabric.GalactifunSpace.planetForDim(dim);
            boolean offWorld = planet != null && !"earth".equals(planet.id());
            boolean highEnd = dim.endsWith("the_end") && corePos.getY() > 256;
            if (!offWorld && !highEnd) {
                return "§7The sky is not close enough here. The hermitage asks for another world, or the End above Y 256.";
            }
        }
        // consecration consumes the tier's seal (design 11.3)
        String sealId = "STILL_SEAL_" + def.tier();
        int found = -1;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (sealId.equals(com.slimefun.fabric.SlimefunItems.idOf(player.getInventory().getItem(i)))) {
                found = i;
                break;
            }
        }
        if (found < 0) {
            return "§7The ground is ready, but the consecration asks for " + sealId.toLowerCase().replace("still_", "the ").replace("_", " ") + ".";
        }
        player.getInventory().getItem(found).shrink(1);
        String key = keyOf(dim, corePos);
        var state = storage.machineState(key);
        state.putBoolean("consecrated", true);
        state.putInt("tier", def.tier());
        state.putLong("consecratedAt", System.currentTimeMillis());
        storage.touchMachines();
        storage.stillUpdate(player.getUUID(), still -> still.putString("seat", key));
        // spectacle: the consecrated core retargets its display rig to the
        // tier-composite — halo rings in the tier palette spinning overhead
        com.slimefun.fabric.horizons.Rigs.retarget(
                player.level(), corePos, "sanctuary_t" + def.tier());
        if (player.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            com.slimefun.fabric.horizons.SnhSounds.play(sl, corePos, "still_bell");
        }
        return "§6The seat is consecrated. Tier " + def.tier() + " — " + def.id() + ".";
    }

    /** The sanctuary tier whose core item is this sf block id, or null. */
    public static StillData.SanctuaryDef byCore(String sfId) {
        StillData.load();
        for (StillData.SanctuaryDef def : StillData.sanctuaries.values()) {
            if (def.core().equals(sfId)) {
                return def;
            }
        }
        return null;
    }
}
