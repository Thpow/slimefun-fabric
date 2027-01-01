package com.slimefun.fabric.still;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Parsed {@code horizons/still_path.json} + {@code horizons/still_garden.json}. */
public final class StillData {

    public record PracticeDef(String id, int unlockRank, int lengthTicks, int base) {}
    public record RenounceItem(String sfId, int count) {}
    public record RankDef(int rank, String name, long cost, int seat, List<RenounceItem> renunciation) {}
    public record SkeletonRule(String fixture, int count, int minCount, String shape,
            int minSide, boolean sameY, String above, int minDy, int within, boolean connected) {}
    public record SanctuaryDef(String id, int tier, String core, int radius,
            List<SkeletonRule> skeleton, int minHarmony) {}
    public record Budget(int base, int halfRate, int restedCapDays, double halfFactor, double diminishedFactor) {}
    public record KalpaDef(long baseCost, int factor, int fullAuraBonusThrough,
            int diminishedDivisor, List<RenounceItem> renunciationPool) {}

    public static Budget budget = new Budget(60, 60, 3, 0.5, 0.1);
    public static KalpaDef kalpa = new KalpaDef(21_000_000L, 8, 10, 2, List.of());
    public static double noveltyRepeat2 = 0.6;
    public static double noveltyRepeat3 = 0.3;
    public static int noveltyMemory = 4;
    public static final Map<String, PracticeDef> practices = new LinkedHashMap<>();
    public static final List<RankDef> ranks = new ArrayList<>();
    public static final Map<Integer, SanctuaryDef> sanctuaries = new LinkedHashMap<>();
    public static final int[] tierMultipliers = {1, 4, 16, 64, 256, 1024, 4096};
    public static double guestHarmony = 0.5;
    public static double clarityPerRank = 0.1;
    public static double vowBonus = 0.15;
    public static int maxVows = 5;
    public static double sanghaPerPlayer = 0.1;
    public static double sanghaCap = 0.3;
    public static final java.util.Set<String> vowIds = new java.util.HashSet<>();
    public static final List<String> wonderIds = new ArrayList<>();
    public static int bonsaiPrunings = 3;
    /** Cultivation tree sapling id -> completed bonsai sf id. */
    public static final Map<String, String> bonsaiSpecies = new LinkedHashMap<>();

    // garden data
    public static final Map<String, String> families = new LinkedHashMap<>();
    public static final List<String> livingVanilla = new ArrayList<>();
    public static final List<String> livingSfPrefixes = new ArrayList<>();
    public static final List<String> livingSfSuffixes = new ArrayList<>();
    public static final List<String> emptinessFamilies = new ArrayList<>();
    public static int electricPenalty = 5;
    public static int androidPenalty = 10;
    public static int mechanicalPenalty = 3;
    public static int hostilePenalty = 2;
    public static int itemPenalty = 1;
    public static final List<String> mechanicalBlocks = new ArrayList<>();
    public static final List<String> zeroingIds = new ArrayList<>();
    public static final Map<String, int[]> storySupplement = new LinkedHashMap<>();
    public static final List<String> zeroingVanilla = new ArrayList<>();

    private static boolean loaded = false;

    private StillData() {}

    private static JsonObject rawPath;

    /** The raw still_path.json root, exposed for lint validation of fields the
     *  runtime does not parse. */
    public static JsonObject rawPath() {
        load();
        return rawPath;
    }

    public static synchronized void load() {
        if (loaded) return;
        loaded = true;
        JsonObject root = loadResource("/slimefun/horizons/still_path.json");
        rawPath = root;
        if (root.has("budget")) {
            JsonObject b = root.getAsJsonObject("budget");
            budget = new Budget(b.get("base").getAsInt(), b.get("halfRate").getAsInt(),
                    b.get("restedCapDays").getAsInt(),
                    b.get("halfFactor").getAsDouble(), b.get("diminishedFactor").getAsDouble());
        }
        if (root.has("novelty")) {
            JsonObject n = root.getAsJsonObject("novelty");
            noveltyRepeat2 = n.get("repeat2").getAsDouble();
            noveltyRepeat3 = n.get("repeat3").getAsDouble();
            noveltyMemory = n.get("memory").getAsInt();
        }
        for (JsonElement el : root.getAsJsonArray("practices")) {
            JsonObject p = el.getAsJsonObject();
            practices.put(p.get("id").getAsString(), new PracticeDef(p.get("id").getAsString(),
                    p.get("unlockRank").getAsInt(), p.get("lengthTicks").getAsInt(), p.get("base").getAsInt()));
        }
        if (root.has("wonders")) {
            for (JsonElement el : root.getAsJsonArray("wonders")) {
                wonderIds.add(el.getAsString());
            }
        }
        if (root.has("bonsai")) {
            JsonObject bonsai = root.getAsJsonObject("bonsai");
            bonsaiPrunings = bonsai.has("prunings") ? bonsai.get("prunings").getAsInt() : 3;
            for (Map.Entry<String, JsonElement> e : bonsai.getAsJsonObject("species").entrySet()) {
                bonsaiSpecies.put(e.getKey(), e.getValue().getAsString());
            }
        }
        if (root.has("vows")) {
            for (JsonElement el : root.getAsJsonArray("vows")) {
                vowIds.add(el.getAsJsonObject().get("id").getAsString());
            }
        }
        if (root.has("kalpa")) {
            JsonObject k = root.getAsJsonObject("kalpa");
            List<RenounceItem> pool = new ArrayList<>();
            if (k.has("renunciationPool")) {
                for (JsonElement ri : k.getAsJsonArray("renunciationPool")) {
                    JsonObject o = ri.getAsJsonObject();
                    pool.add(new RenounceItem(o.get("sf").getAsString(),
                            o.has("count") ? o.get("count").getAsInt() : 1));
                }
            }
            kalpa = new KalpaDef(k.get("baseCost").getAsLong(), k.get("factor").getAsInt(),
                    k.has("fullAuraBonusThrough") ? k.get("fullAuraBonusThrough").getAsInt() : 10,
                    k.has("diminishedDivisor") ? k.get("diminishedDivisor").getAsInt() : 2,
                    List.copyOf(pool));
        }
        for (JsonElement el : root.getAsJsonArray("ranks")) {
            JsonObject r = el.getAsJsonObject();
            List<RenounceItem> ren = new ArrayList<>();
            for (JsonElement ri : r.getAsJsonArray("renunciation")) {
                JsonObject o = ri.getAsJsonObject();
                ren.add(new RenounceItem(o.get("sf").getAsString(),
                        o.has("count") ? o.get("count").getAsInt() : 1));
            }
            ranks.add(new RankDef(r.get("rank").getAsInt(), r.get("name").getAsString(),
                    r.get("cost").getAsLong(), r.get("seat").getAsInt(), List.copyOf(ren)));
        }
        for (JsonElement el : root.getAsJsonArray("sanctuaries")) {
            JsonObject s = el.getAsJsonObject();
            List<SkeletonRule> rules = new ArrayList<>();
            for (JsonElement rl : s.getAsJsonArray("skeleton")) {
                JsonObject o = rl.getAsJsonObject();
                rules.add(new SkeletonRule(
                        o.get("fixture").getAsString(),
                        o.has("count") ? o.get("count").getAsInt() : 0,
                        o.has("minCount") ? o.get("minCount").getAsInt() : 0,
                        o.has("shape") ? o.get("shape").getAsString() : null,
                        o.has("minSide") ? o.get("minSide").getAsInt() : 0,
                        o.has("sameY") && o.get("sameY").getAsBoolean(),
                        o.has("above") ? o.get("above").getAsString() : null,
                        o.has("minDy") ? o.get("minDy").getAsInt() : 0,
                        o.has("within") ? o.get("within").getAsInt() : 0,
                        o.has("connected") && o.get("connected").getAsBoolean()));
            }
            SanctuaryDef def = new SanctuaryDef(s.get("id").getAsString(), s.get("tier").getAsInt(),
                    s.get("core").getAsString(), s.get("radius").getAsInt(),
                    List.copyOf(rules), s.has("minHarmony") ? s.get("minHarmony").getAsInt() : 0);
            sanctuaries.put(def.tier(), def);
        }
        if (root.has("multipliers")) {
            JsonObject m = root.getAsJsonObject("multipliers");
            guestHarmony = m.get("guestHarmony").getAsDouble();
            clarityPerRank = m.get("clarityPerRank").getAsDouble();
            vowBonus = m.get("vowBonus").getAsDouble();
            maxVows = m.get("maxVows").getAsInt();
            sanghaPerPlayer = m.get("sanghaPerPlayer").getAsDouble();
            sanghaCap = m.get("sanghaCap").getAsDouble();
        }

        JsonObject garden = loadResource("/slimefun/horizons/still_garden.json");
        for (Map.Entry<String, JsonElement> e
                : garden.getAsJsonObject("families").getAsJsonObject("map").entrySet()) {
            families.put(e.getKey(), e.getValue().getAsString());
        }
        JsonObject living = garden.getAsJsonObject("livingSpecies");
        for (JsonElement el : living.getAsJsonArray("vanilla")) livingVanilla.add(el.getAsString());
        for (JsonElement el : living.getAsJsonArray("sfPrefixes")) livingSfPrefixes.add(el.getAsString());
        for (JsonElement el : living.getAsJsonArray("sfSuffixes")) livingSfSuffixes.add(el.getAsString());
        for (JsonElement el : garden.getAsJsonObject("emptiness").getAsJsonArray("surfaceFamilies")) {
            emptinessFamilies.add(el.getAsString());
        }
        JsonObject quiet = garden.getAsJsonObject("quiet");
        electricPenalty = quiet.get("electricPenalty").getAsInt();
        androidPenalty = quiet.get("androidPenalty").getAsInt();
        mechanicalPenalty = quiet.get("mechanicalPenalty").getAsInt();
        hostilePenalty = quiet.get("hostilePenalty").getAsInt();
        itemPenalty = quiet.get("itemPenalty").getAsInt();
        for (JsonElement el : quiet.getAsJsonArray("mechanicalBlocks")) mechanicalBlocks.add(el.getAsString());
        for (JsonElement el : quiet.getAsJsonArray("zeroingIds")) zeroingIds.add(el.getAsString());
        if (garden.has("storySupplement")) {
            for (var e : garden.getAsJsonObject("storySupplement").entrySet()) {
                if ("comment".equals(e.getKey()) || !e.getValue().isJsonArray()) {
                    continue;
                }
                var arr = e.getValue().getAsJsonArray();
                int[] vector = new int[9];
                for (int i = 0; i < Math.min(9, arr.size()); i++) {
                    vector[i] = arr.get(i).getAsInt();
                }
                storySupplement.put(e.getKey(), vector);
            }
        }
        for (JsonElement el : quiet.getAsJsonArray("zeroingVanilla")) zeroingVanilla.add(el.getAsString());
    }

    public static RankDef rank(int rank) {
        for (RankDef def : ranks) {
            if (def.rank() == rank) return def;
        }
        return null;
    }

    public static int tierMultiplier(int tier) {
        if (tier < 1 || tier > tierMultipliers.length) return 1;
        return tierMultipliers[tier - 1];
    }

    /** Insight cost of the next Kalpa when {@code currentKalpa} have already
     *  been completed. The first Kalpa uses k=0 (base cost), then x8 each. */
    public static long kalpaCost(int currentKalpa) {
        load();
        long cost = kalpa.baseCost();
        for (int i = 0; i < currentKalpa; i++) {
            if (cost > Long.MAX_VALUE / kalpa.factor()) {
                return Long.MAX_VALUE;
            }
            cost *= kalpa.factor();
        }
        return cost;
    }

    /** The server-chosen renunciation for the next Kalpa. Deterministic per
     *  player and Kalpa so a logout or restart cannot reroll the demand. */
    public static RenounceItem kalpaRenunciation(java.util.UUID player, int currentKalpa) {
        load();
        if (kalpa.renunciationPool().isEmpty()) {
            return null;
        }
        int index = Math.floorMod(player.hashCode() + currentKalpa * 31,
                kalpa.renunciationPool().size());
        return kalpa.renunciationPool().get(index);
    }

    /** Flat +1 radius through Kalpa 10, then half-rate progression with floor
     *  rounding (design 9.3's diminishing returns, made explicit in data). */
    public static int kalpaAuraBonus(int kalpaCount) {
        load();
        if (kalpaCount <= 0) {
            return 0;
        }
        int full = Math.min(kalpaCount, kalpa.fullAuraBonusThrough());
        int extra = Math.max(0, kalpaCount - kalpa.fullAuraBonusThrough());
        int divisor = Math.max(1, kalpa.diminishedDivisor());
        return full + extra / divisor;
    }

    private static JsonObject loadResource(String path) {
        InputStream stream = StillData.class.getResourceAsStream(path);
        if (stream == null) {
            throw new IllegalStateException("Missing data file: " + path);
        }
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not read " + path, e);
        }
    }
}
