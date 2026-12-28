package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slimefun.fabric.crafting.Ingredient;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

/**
 * Progression-cost audit for the Horizons seal ladder.
 *
 * <p>The model deliberately differs from reachability: ordinary consumed inputs
 * are flattened with counts, while Horizons seals are reusable catalysts. A
 * milestone therefore pays the seal's acquisition cost once even when several
 * intermediate recipes require it. Vanilla items are axioms; GEO, drop and
 * empty-input generated outputs count as one raw acquisition unit. Machine
 * time uses the recipe's nominal seconds divided by machine speed, and energy
 * uses the configured draw per half-second Slimefun tick.</p>
 */
public final class PacingReport {
    private static final String CONFIG_RESOURCE = "/slimefun/horizons/pacing.json";
    private static final double INFINITE = 1.0e100;

    private record Counted(String ref, int count) {}

    private record Edge(String type, List<Counted> inputs, List<Counted> outputs,
            double machineSeconds, double machineEnergy, int chance, List<Counted> catalysts) {
        Edge {
            inputs = mergeCounted(inputs);
            catalysts = mergeCounted(catalysts);
        }

        Edge(String type, List<Counted> inputs, List<Counted> outputs,
                double machineSeconds, double machineEnergy, int chance) {
            this(type, inputs, outputs, machineSeconds, machineEnergy, chance, List.of());
        }

        private static List<Counted> mergeCounted(List<Counted> counted) {
            Map<String, Integer> merged = new LinkedHashMap<>();
            for (Counted entry : counted) {
                merged.merge(entry.ref(), entry.count(), Integer::sum);
            }
            return merged.entrySet().stream()
                    .map(entry -> new Counted(entry.getKey(), entry.getValue()))
                    .toList();
        }
    }

    private record Cost(double resource, double machineSeconds, double energy, int depth,
            Set<String> catalysts) {
        static Cost infinite() {
            return new Cost(INFINITE, INFINITE, INFINITE, Integer.MAX_VALUE / 2, Set.of());
        }

        static Cost leaf() {
            return new Cost(1, 0, 0, 0, Set.of());
        }

        boolean finite() {
            return resource < INFINITE / 2;
        }
    }

    private record Graph(Map<String, Cost> costs, Map<String, Edge> choices,
            Map<String, String> leafKinds, Map<String, List<Edge>> producers) {
        Cost cost(String ref) {
            if (ref.startsWith("mc:")) {
                return Cost.leaf();
            }
            return costs.getOrDefault(ref, Cost.infinite());
        }
    }

    private record Config(double minStepRatio, double maxStepRatio, List<String> milestones,
            List<String> observed, double stillDailyInsight, double stillMinStep,
            double stillMaxStep, Set<String> stillRecipeExempt) {}

    /** One report row. {@code progressionCost} is the flattened raw vanilla/GEO/drop
     *  acquisition cost, including reusable catalyst infrastructure exactly once. */
    public record Row(String id, double progressionCost, Double stepRatio,
            int depth, double machineSeconds, double energy, Map<String, Double> rawInputs) {}

    /** One Still Path ladder row: a rank or a sanctuary tier. {@code insightDays} is
     *  the rank's Insight cost over the daily base budget (zero for sanctuary rows);
     *  {@code materialCost} flattens the renunciation set plus the seat seal (ranks) or
     *  the core, seal and fixtures (sanctuaries). */
    public record StillRow(String id, String kind, double materialCost, double insightDays,
            Double materialStep, Double insightStep, List<String> uncraftable) {}

    public record Report(List<Row> rows, List<Row> observedRows, List<String> violations,
            String markdown, List<StillRow> stillRows) {}

    private record Extraction(List<Edge> edges, Map<String, String> leafKinds) {
        Map<String, List<Edge>> producers() {
            Map<String, List<Edge>> out = new HashMap<>();
            for (Edge edge : edges) {
                for (Counted output : edge.outputs()) {
                    out.computeIfAbsent(output.ref(), k -> new ArrayList<>()).add(edge);
                }
            }
            return out;
        }
    }

    private record Aggregate(double resource, double machineSeconds, double energy) {}

    /** Consumable raw leaves plus the maximum simultaneous copies required of
     *  each reusable catalyst. Keeping those two halves separate makes expansion
     *  memoizable: reusable infrastructure is shared across the acquisition plan,
     *  while every simultaneous physical copy still pays the catalyst's consumed
     *  ingredients. */
    private record RawExpansion(Map<String, Double> raw, Map<String, Integer> catalysts) {
        static RawExpansion single(String key) {
            Map<String, Double> raw = new LinkedHashMap<>();
            raw.put(key, 1.0);
            return new RawExpansion(raw, Map.of());
        }

        static RawExpansion unresolved(String ref) {
            Map<String, Double> raw = new LinkedHashMap<>();
            raw.put("unresolved:" + displayRef(ref), 1.0);
            return new RawExpansion(raw, Map.of());
        }
    }

    private PacingReport() {}

    public static Report analyze() {
        Config config = loadConfig();
        Extraction extraction = extract();
        Map<String, Double> sealEstimates = new LinkedHashMap<>();
        for (String milestone : config.milestones()) {
            if (milestone.startsWith("HZ_SEAL_") || milestone.matches("HZ_CASING_T\\d+")) {
                sealEstimates.put(milestone, INFINITE);
            }
        }

        Graph graph = null;
        for (String seal : sealEstimates.keySet()) {
            graph = solve(extraction, sealEstimates);
            Cost cost = graph.cost("sf:" + seal);
            sealEstimates.put(seal, acquisitionScalar(cost, sealEstimates));
        }
        graph = solve(extraction, sealEstimates);

        List<Row> rows = new ArrayList<>();
        Map<String, Aggregate> aggregates = new HashMap<>();
        Map<String, RawExpansion> rawMemo = new HashMap<>();
        Map<String, Integer> rawDepthMemo = new HashMap<>();
        Double previous = null;
        for (String milestone : config.milestones()) {
            String ref = canonicalLooseRef(milestone);
            Cost cost = graph.cost(ref);
            Aggregate aggregate = aggregate(ref, graph, aggregates, new HashSet<>());
            Map<String, Double> raw = new LinkedHashMap<>();
            expandRaw(ref, 1, graph, raw, rawMemo, rawDepthMemo);
            double progression = cost.finite()
                    ? raw.values().stream().mapToDouble(Double::doubleValue).sum() : INFINITE;
            Double ratio = previous != null && previous > 0 && progression < INFINITE / 2
                    ? progression / previous : null;
            rows.add(new Row(milestone, progression, ratio,
                    recipeDepth(ref, graph), aggregate.machineSeconds(), aggregate.energy(), raw));
            previous = progression;
        }

        List<Row> observedRows = new ArrayList<>();
        for (String milestone : config.observed()) {
            String ref = canonicalLooseRef(milestone);
            Cost cost = graph.cost(ref);
            Aggregate aggregate = aggregate(ref, graph, aggregates, new HashSet<>());
            Map<String, Double> raw = new LinkedHashMap<>();
            expandRaw(ref, 1, graph, raw, rawMemo, rawDepthMemo);
            double progression = cost.finite()
                    ? raw.values().stream().mapToDouble(Double::doubleValue).sum() : INFINITE;
            observedRows.add(new Row(milestone, progression, null,
                    recipeDepth(ref, graph), aggregate.machineSeconds(), aggregate.energy(), raw));
            // Capstones form a dependency chain outside the ladder; make each
            // measured seal available as a catalyst estimate for the next one.
            sealEstimates.put(milestone, progression);
        }

        // ---- Still Path ladder: Insight days and material cost per rank and
        // sanctuary tier, plus the survival-craftability sweep that would have
        // caught the Empty Seat gap ----
        List<StillRow> stillRows = new ArrayList<>();
        com.slimefun.fabric.still.StillData.load();
        double prevRankMat = -1;
        double prevInsightDays = -1;
        for (com.slimefun.fabric.still.StillData.RankDef rank
                : com.slimefun.fabric.still.StillData.ranks) {
            double mat = 0;
            boolean finite = true;
            List<String> unc = new ArrayList<>();
            java.util.Set<String> counted = new java.util.HashSet<>();
            for (com.slimefun.fabric.still.StillData.RenounceItem cost : rank.renunciation()) {
                double c = stillComponentCost(cost.sfId(), cost.count(), graph, sealEstimates, counted);
                if (c >= INFINITE / 2) {
                    finite = false;
                    unc.add(cost.sfId());
                } else {
                    mat += c;
                }
            }
            var seatDef = com.slimefun.fabric.still.StillData.sanctuaries.get(rank.seat());
            if (seatDef != null) {
                double c = stillComponentCost("STILL_SEAL_" + seatDef.tier(), 1, graph, sealEstimates, counted);
                if (c >= INFINITE / 2) {
                    finite = false;
                    unc.add("STILL_SEAL_" + seatDef.tier());
                } else {
                    mat += c;
                }
            }
            double days = rank.cost() / config.stillDailyInsight();
            Double matStep = prevRankMat > 0 && finite ? mat / prevRankMat : null;
            Double dayStep = prevInsightDays > 0 ? days / prevInsightDays : null;
            stillRows.add(new StillRow("rank " + rank.rank() + " " + rank.name(), "rank",
                    finite ? mat : INFINITE, days, matStep, dayStep, List.copyOf(unc)));
            if (finite) {
                prevRankMat = mat;
            }
            prevInsightDays = days;
        }
        double prevSancMat = -1;
        for (com.slimefun.fabric.still.StillData.SanctuaryDef def
                : com.slimefun.fabric.still.StillData.sanctuaries.values()) {
            double mat = 0;
            boolean finite = true;
            List<String> unc = new ArrayList<>();
            java.util.Set<String> counted = new java.util.HashSet<>();
            double core = stillComponentCost(def.core(), 1, graph, sealEstimates, counted);
            if (core >= INFINITE / 2) {
                finite = false;
                unc.add(def.core());
            } else {
                mat += core;
            }
            double seal = stillComponentCost("STILL_SEAL_" + def.tier(), 1, graph, sealEstimates, counted);
            if (seal >= INFINITE / 2) {
                finite = false;
                unc.add("STILL_SEAL_" + def.tier());
            } else {
                mat += seal;
            }
            for (com.slimefun.fabric.still.StillData.SkeletonRule rule : def.skeleton()) {
                int count = rule.count() > 0 ? rule.count() : rule.minCount();
                if (rule.fixture().equals(def.core())) {
                    continue; // the core is already counted once
                }
                double c = stillComponentCost(rule.fixture(), count, graph, sealEstimates, counted);
                if (c >= INFINITE / 2) {
                    finite = false;
                    unc.add(rule.fixture());
                } else {
                    mat += c;
                }
            }
            Double matStep = prevSancMat > 0 && finite ? mat / prevSancMat : null;
            stillRows.add(new StillRow("tier " + def.tier() + " " + def.id(), "sanctuary",
                    finite ? mat : INFINITE, 0, matStep, null, List.copyOf(unc)));
            if (finite) {
                prevSancMat = mat;
            }
        }
        // every stillpath addon item must be survival-craftable unless exempt —
        // the sweep that would have caught the Empty Seat gap
        List<String> stillUncraftableItems = new ArrayList<>();
        try (var in = PacingReport.class.getResourceAsStream("/slimefun/addons/stillpath.json")) {
            if (in != null) {
                JsonObject addon = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                for (String itemId : addon.getAsJsonObject("items").keySet()) {
                    if (config.stillRecipeExempt().contains(itemId)) {
                        continue;
                    }
                    double c = stillComponentCost(itemId, 1, graph, sealEstimates);
                    if (c >= INFINITE / 2) {
                        stillUncraftableItems.add(itemId);
                    }
                }
            }
        } catch (Exception e) {
            stillUncraftableItems.add("(addon unreadable: " + e.getMessage() + ")");
        }

        List<String> violations = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (!(row.progressionCost() > 0) || row.progressionCost() >= INFINITE / 2) {
                violations.add(row.id() + ": no finite cheapest recipe path");
                continue;
            }
            if (i == 0) {
                continue;
            }
            Row prior = rows.get(i - 1);
            if (row.progressionCost() <= prior.progressionCost()) {
                violations.add(row.id() + ": cost is not monotonic after " + prior.id()
                        + " (" + format(row.progressionCost()) + " <= "
                        + format(prior.progressionCost()) + ")");
            }
            if (row.stepRatio() == null) {
                violations.add(row.id() + ": step ratio is undefined after " + prior.id());
            } else if (row.stepRatio() < config.minStepRatio()
                    || row.stepRatio() > config.maxStepRatio()) {
                violations.add(row.id() + ": step ratio " + format(row.stepRatio())
                        + "x is outside [" + format(config.minStepRatio()) + "x, "
                        + format(config.maxStepRatio()) + "x] after " + prior.id());
            }
        }
        for (int i = 0; i < stillRows.size(); i++) {
            StillRow row = stillRows.get(i);
            if (!row.uncraftable().isEmpty()) {
                violations.add(row.id() + ": not survival-craftable: "
                        + String.join(", ", row.uncraftable()));
                continue;
            }
            if (row.materialCost() >= INFINITE / 2) {
                violations.add(row.id() + ": no finite cheapest recipe path");
                continue;
            }
            if ("rank".equals(row.kind())) {
                if (row.insightStep() != null
                        && (row.insightStep() < config.stillMinStep()
                                || row.insightStep() > config.stillMaxStep())) {
                    violations.add(row.id() + ": insight step " + format(row.insightStep())
                            + "x is outside [" + format(config.stillMinStep()) + "x, "
                            + format(config.stillMaxStep()) + "x]");
                }
                if (row.insightStep() != null && row.insightStep() <= 1.0) {
                    violations.add(row.id() + ": insight cost does not steepen");
                }
            }
            // material cost is a report column rather than the pacing lever:
            // renunciation sets are design-fixed and their flattened costs
            // legitimately wiggle — but a strong inversion means a mispriced
            // recipe (the seal-7 pattern), so anything below half is a violation
            // an inversion only signals a mispriced recipe when material is a
            // real gate — below the significance floor both steps are flavor-cost
            if (row.materialStep() != null && row.materialStep() < 0.5
                    && priorMaterial(stillRows, i) >= 1000) {
                violations.add(row.id() + ": material cost inverts ("
                        + format(row.materialStep()) + "x)");
            }
        }
        for (String itemId : stillUncraftableItems) {
            violations.add("stillpath item " + itemId + " is not survival-craftable");
        }
        Report report = new Report(rows, List.copyOf(observedRows), List.copyOf(violations), null,
                List.copyOf(stillRows));
        return new Report(rows, List.copyOf(observedRows), List.copyOf(violations),
                markdown(report, config, graph), List.copyOf(stillRows));
    }

    /** Writes the markdown report below the Gradle build directory and returns its path. */
    public static Path writeMarkdown(Report report) {
        Path buildDir = Path.of(System.getProperty("slimefun.buildDir", "build"));
        Path out = buildDir.resolve("reports/pacing.md");
        try {
            Files.createDirectories(out.getParent());
            Files.writeString(out, report.markdown(), StandardCharsets.UTF_8);
            return out;
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not write pacing report to " + out, e);
        }
    }

    /** DataLint validation for horizons/pacing.json. */
    public static List<String> validateConfig() {
        List<String> errors = new ArrayList<>();
        JsonObject root = configJson(errors);
        if (root == null) {
            return errors;
        }
        double min = number(root, "minStepRatio", errors);
        double max = number(root, "maxStepRatio", errors);
        if (!Double.isFinite(min) || !Double.isFinite(max) || min <= 1 || max <= min) {
            errors.add("thresholds must be finite and satisfy 1 < minStepRatio < maxStepRatio");
        }
        if (!root.has("milestones") || !root.get("milestones").isJsonArray()
                || root.getAsJsonArray("milestones").isEmpty()) {
            errors.add("milestones must be a non-empty array");
            return errors;
        }
        List<String> milestones = new ArrayList<>();
        for (JsonElement el : root.getAsJsonArray("milestones")) {
            if (!el.isJsonPrimitive()) {
                errors.add("milestones entries must be item id strings");
                continue;
            }
            String id = el.getAsString();
            if (!SlimefunData.items.has(id)) {
                errors.add("unknown milestone item '" + id + "'");
            }
            if (milestones.contains(id)) {
                errors.add("duplicate milestone '" + id + "'");
            }
            milestones.add(id);
        }
        List<String> observed = new ArrayList<>();
        if (root.has("observed")) {
            if (!root.get("observed").isJsonArray()) {
                errors.add("observed must be an array");
            } else {
                for (JsonElement el : root.getAsJsonArray("observed")) {
                    if (!el.isJsonPrimitive()) {
                        errors.add("observed entries must be item id strings");
                        continue;
                    }
                    String id = el.getAsString();
                    if (!SlimefunData.items.has(id)) {
                        errors.add("unknown observed item '" + id + "'");
                    }
                    if (milestones.contains(id) || observed.contains(id)) {
                        errors.add("duplicate observed item '" + id + "'");
                    }
                    observed.add(id);
                }
            }
        }
        if (root.has("still")) {
            if (!root.get("still").isJsonObject()) {
                errors.add("still must be an object");
            } else {
                JsonObject still = root.getAsJsonObject("still");
                if (still.has("recipeExempt")) {
                    if (!still.get("recipeExempt").isJsonArray()) {
                        errors.add("still.recipeExempt must be an array");
                    } else {
                        for (JsonElement el : still.getAsJsonArray("recipeExempt")) {
                            if (!el.isJsonPrimitive() || !SlimefunData.items.has(el.getAsString())) {
                                errors.add("still.recipeExempt names unknown item '"
                                        + (el.isJsonPrimitive() ? el.getAsString() : el) + "'");
                            }
                        }
                    }
                }
                if (still.has("dailyInsight") && still.get("dailyInsight").getAsDouble() <= 0) {
                    errors.add("still.dailyInsight must be positive");
                }
            }
        }
        requireCoverage(errors, milestones, "INFINITE_INGOT");
        for (String id : SlimefunData.items.keySet()) {
            if (((id.startsWith("HZ_SEAL_") && Ingredient.sealTier(id) >= 0)
                    || id.matches("HZ_CASING_T\\d+"))
                    && !milestones.contains(id)) {
                errors.add("milestones omits progression item '" + id + "'");
            }
            if (id.startsWith("HZ_SEAL_") && Ingredient.sealTier(id) < 0 && !observed.contains(id)) {
                errors.add("observed omits off-ladder seal '" + id + "'");
            }
        }
        return errors;
    }

    private static void requireCoverage(List<String> errors, List<String> milestones, String id) {
        if (SlimefunData.items.has(id) && !milestones.contains(id)) {
            errors.add("milestones omits progression item '" + id + "'");
        }
    }

    private static double number(JsonObject root, String key, List<String> errors) {
        if (!root.has(key) || !root.get(key).isJsonPrimitive()) {
            errors.add("missing numeric '" + key + "'");
            return Double.NaN;
        }
        try {
            return root.get(key).getAsDouble();
        } catch (RuntimeException e) {
            errors.add("'" + key + "' must be numeric");
            return Double.NaN;
        }
    }

    private static Config loadConfig() {
        List<String> errors = new ArrayList<>();
        JsonObject root = configJson(errors);
        if (root == null) {
            throw new IllegalStateException("pacing.json could not be loaded: " + errors);
        }
        List<String> milestones = new ArrayList<>();
        for (JsonElement el : root.getAsJsonArray("milestones")) {
            milestones.add(el.getAsString());
        }
        List<String> observed = new ArrayList<>();
        if (root.has("observed") && root.get("observed").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("observed")) {
                observed.add(el.getAsString());
            }
        }
        double stillDaily = 60;
        double stillMin = root.get("minStepRatio").getAsDouble();
        double stillMax = root.get("maxStepRatio").getAsDouble();
        Set<String> stillExempt = new HashSet<>();
        if (root.has("still") && root.get("still").isJsonObject()) {
            JsonObject still = root.getAsJsonObject("still");
            if (still.has("dailyInsight")) {
                stillDaily = still.get("dailyInsight").getAsDouble();
            }
            if (still.has("minStepRatio")) {
                stillMin = still.get("minStepRatio").getAsDouble();
            }
            if (still.has("maxStepRatio")) {
                stillMax = still.get("maxStepRatio").getAsDouble();
            }
            if (still.has("recipeExempt") && still.get("recipeExempt").isJsonArray()) {
                for (JsonElement el : still.getAsJsonArray("recipeExempt")) {
                    stillExempt.add(el.getAsString());
                }
            }
        }
        return new Config(root.get("minStepRatio").getAsDouble(),
                root.get("maxStepRatio").getAsDouble(), List.copyOf(milestones), List.copyOf(observed),
                stillDaily, stillMin, stillMax, Set.copyOf(stillExempt));
    }

    private static JsonObject configJson(List<String> errors) {
        try (var in = PacingReport.class.getResourceAsStream(CONFIG_RESOURCE)) {
            if (in == null) {
                errors.add("horizons/pacing.json is missing");
                return null;
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (Exception e) {
            errors.add("horizons/pacing.json is malformed: " + e.getMessage());
            return null;
        }
    }

    private static Graph solve(Extraction extraction, Map<String, Double> sealEstimates) {
        Map<String, Cost> costs = new HashMap<>();
        Map<String, Edge> choices = new HashMap<>();
        for (String leaf : extraction.leafKinds().keySet()) {
            costs.put(leaf, Cost.leaf());
        }
        Graph view = new Graph(costs, choices, extraction.leafKinds(), extraction.producers());
        for (int iteration = 0; iteration < 200; iteration++) {
            boolean changed = false;
            for (Edge edge : extraction.edges()) {
                Candidate candidate = evaluate(edge, view, sealEstimates);
                if (candidate == null) {
                    continue;
                }
                for (Counted output : edge.outputs()) {
                    Cost scaled = candidate.scale(output.count());
                    Cost existing = costs.getOrDefault(output.ref(), Cost.infinite());
                    if (better(scaled, existing, sealEstimates)) {
                        costs.put(output.ref(), scaled);
                        choices.put(output.ref(), edge);
                        changed = true;
                    }
                }
            }
            if (!changed) {
                break;
            }
        }
        return new Graph(Map.copyOf(costs), Map.copyOf(choices), extraction.leafKinds(),
                extraction.producers());
    }

    private record Candidate(double resource, double machineSeconds, double energy,
            int depth, Set<String> catalysts) {
        Cost scale(int outputCount) {
            double divisor = Math.max(1, outputCount);
            return new Cost(resource / divisor, machineSeconds / divisor, energy / divisor,
                    depth, catalysts);
        }
    }

    private static Candidate evaluate(Edge edge, Graph graph, Map<String, Double> estimates) {
        double resource = 0;
        double machineSeconds = edge.machineSeconds();
        double energy = edge.machineEnergy();
        int depth = 0;
        Set<String> catalysts = new HashSet<>();
        for (Counted required : edge.catalysts()) {
            Cost cost = graph.cost(required.ref());
            if (!cost.finite()) {
                return null;
            }
            depth = Math.max(depth, cost.depth());
            catalysts.addAll(cost.catalysts());
            catalysts.add(required.ref().substring(3));
            // A structure needs all of its casing copies at once. One copy is the
            // representative reusable infrastructure dependency; each additional
            // physical copy still has to be manufactured, while shared catalysts
            // such as the Infinity seal can gate every copy's production.
            if (required.count() > 1) {
                resource += cost.resource() * (required.count() - 1);
                machineSeconds += cost.machineSeconds() * (required.count() - 1);
                energy += cost.energy() * (required.count() - 1);
            }
        }
        for (Counted input : edge.inputs()) {
            Cost cost = graph.cost(input.ref());
            if (!cost.finite()) {
                return null;
            }
            depth = Math.max(depth, cost.depth());
            catalysts.addAll(cost.catalysts());
            // Even when an Ancient Altar ritual consumes its previous seal, that
            // same physical seal may first have gated production of the other
            // offerings. Counting it again as a separate consumed input would
            // double-charge the acquisition plan; raw expansion still flattens
            // the one required seal fully.
            if (isCatalyst(input.ref())) {
                catalysts.add(input.ref().substring(3));
                // Repeated non-consumed seal slots are simultaneous physical copies.
                // Keep one representative as the reusable catalyst dependency and
                // charge the marginal production cost of the extra copies.
                if (input.count() > 1) {
                    resource += cost.resource() * (input.count() - 1);
                    machineSeconds += cost.machineSeconds() * (input.count() - 1);
                    energy += cost.energy() * (input.count() - 1);
                }
            } else {
                resource += cost.resource() * input.count();
                machineSeconds += cost.machineSeconds() * input.count();
                energy += cost.energy() * input.count();
            }
        }
        double factor = 100.0 / Math.max(1, edge.chance());
        return new Candidate(resource * factor, machineSeconds * factor, energy * factor,
                depth + 1, normalizeCatalysts(catalysts));
    }

    private static boolean better(Cost candidate, Cost existing, Map<String, Double> estimates) {
        double newScalar = acquisitionScalar(candidate, estimates);
        double oldScalar = acquisitionScalar(existing, estimates);
        if (newScalar < oldScalar - 1.0e-9) {
            return true;
        }
        if (Math.abs(newScalar - oldScalar) > 1.0e-9) {
            return false;
        }
        if (candidate.machineSeconds() < existing.machineSeconds() - 1.0e-9) {
            return true;
        }
        if (Math.abs(candidate.machineSeconds() - existing.machineSeconds()) > 1.0e-9) {
            return false;
        }
        if (candidate.energy() < existing.energy() - 1.0e-9) {
            return true;
        }
        return Math.abs(candidate.energy() - existing.energy()) <= 1.0e-9
                && candidate.depth() < existing.depth();
    }

    /** material cost of the previous row of the same kind in the ladder, or 0 */
    private static double priorMaterial(List<StillRow> rows, int index) {
        String kind = rows.get(index).kind();
        for (int i = index - 1; i >= 0; i--) {
            if (rows.get(i).kind().equals(kind) && rows.get(i).materialCost() < INFINITE / 2) {
                return rows.get(i).materialCost();
            }
        }
        return 0;
    }

    /** flattened progression cost of {@code count} of one sf or vanilla item.
     *  {@code countedCatalysts} dedupes reusable catalysts across the row:
     *  a shared seal satisfies every component it gates and is charged once. */
    private static double stillComponentCost(String sfId, int count, Graph graph,
            Map<String, Double> sealEstimates, java.util.Set<String> countedCatalysts) {
        String ref = canonicalLooseRef(sfId);
        Cost cost = graph.cost(ref);
        if (!cost.finite()) {
            return INFINITE;
        }
        // vanilla refs are axioms at one raw unit each
        if (ref.startsWith("mc:")) {
            return count;
        }
        // a reusable catalyst is acquired once no matter how many of the
        // component are crafted — only the consumed resources scale with count
        double oneTime = 0;
        for (String catalyst : cost.catalysts()) {
            if (!countedCatalysts.add(catalyst)) {
                continue;
            }
            double estimate = sealEstimates.getOrDefault(catalyst, INFINITE);
            if (estimate >= INFINITE / 2) {
                return INFINITE;
            }
            oneTime += estimate;
        }
        return cost.resource() * count + oneTime;
    }

    private static double stillComponentCost(String sfId, int count, Graph graph,
            Map<String, Double> sealEstimates) {
        return stillComponentCost(sfId, count, graph, sealEstimates, new java.util.HashSet<>());
    }

    private static double acquisitionScalar(Cost cost, Map<String, Double> estimates) {
        if (!cost.finite()) {
            return INFINITE;
        }
        double total = cost.resource();
        for (String catalyst : cost.catalysts()) {
            double estimate = estimates.getOrDefault(catalyst, INFINITE);
            if (estimate >= INFINITE / 2) {
                return INFINITE;
            }
            total += estimate;
        }
        return total;
    }

    /** Higher ladder seals satisfy lower-seal requirements, so only the highest
     *  required ladder seal is a distinct acquisition dependency. */
    private static Set<String> normalizeCatalysts(Set<String> catalysts) {
        int highestTier = -1;
        String highest = null;
        Set<String> out = new LinkedHashSet<>();
        for (String catalyst : catalysts) {
            int tier = Ingredient.sealTier(catalyst);
            if (tier >= 0) {
                if (tier > highestTier) {
                    highestTier = tier;
                    highest = catalyst;
                }
            } else {
                out.add(catalyst);
            }
        }
        if (highest != null) {
            out.add(highest);
        }
        return Set.copyOf(out);
    }

    /** Longest dependency chain in the selected cheapest recipe graph. Cyclic
     *  back-edges are cut: they cannot belong to a finite first-acquisition plan. */
    private static int recipeDepth(String ref, Graph graph) {
        return recipeDepth(ref, graph, new HashMap<>(), new HashSet<>());
    }

    private static int recipeDepth(String ref, Graph graph, Map<String, Integer> memo,
            Set<String> visiting) {
        if (ref.startsWith("mc:") || graph.leafKinds().containsKey(ref)) {
            return 0;
        }
        Integer cached = memo.get(ref);
        if (cached != null) {
            return cached;
        }
        Edge edge = graph.choices().get(ref);
        if (edge == null || !visiting.add(ref)) {
            return 0;
        }
        int deepest = 0;
        for (Counted input : edge.inputs()) {
            deepest = Math.max(deepest, recipeDepth(input.ref(), graph, memo, visiting));
        }
        for (Counted catalyst : edge.catalysts()) {
            deepest = Math.max(deepest, recipeDepth(catalyst.ref(), graph, memo, visiting));
        }
        visiting.remove(ref);
        int depth = deepest + 1;
        memo.put(ref, depth);
        return depth;
    }

    private static Aggregate aggregate(String ref, Graph graph, Map<String, Aggregate> memo,
            Set<String> visiting) {
        if (memo.containsKey(ref)) {
            return memo.get(ref);
        }
        if (!visiting.add(ref)) {
            return new Aggregate(0, 0, 0);
        }
        Cost cost = graph.cost(ref);
        double resource = cost.finite() ? cost.resource() : 0;
        double seconds = cost.finite() ? cost.machineSeconds() : 0;
        double energy = cost.finite() ? cost.energy() : 0;
        for (String catalyst : cost.catalysts()) {
            Aggregate nested = aggregate("sf:" + catalyst, graph, memo, visiting);
            resource += nested.resource();
            seconds += nested.machineSeconds();
            energy += nested.energy();
        }
        visiting.remove(ref);
        Aggregate out = new Aggregate(resource, seconds, energy);
        memo.put(ref, out);
        return out;
    }

    private static void expandRaw(String ref, double amount, Graph graph, Map<String, Double> raw,
            Map<String, RawExpansion> memo, Map<String, Integer> depthMemo) {
        RawExpansion root = expandRawUnit(ref, graph, memo, depthMemo, new HashSet<>());
        for (var entry : root.raw().entrySet()) {
            raw.merge(entry.getKey(), entry.getValue() * amount, Double::sum);
        }

        // Catalyst production is a closure problem, not a tree walk. Reusable
        // catalyst requirements keep their simultaneous copy counts; copies of
        // the same installation are shared to the maximum count needed anywhere
        // in the plan, while consumable ingredients are paid once per copy.
        Map<String, Integer> required = new LinkedHashMap<>();
        mergeCatalysts(required, root.catalysts());
        Map<String, Integer> expanded = new HashMap<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (var requirement : new ArrayList<>(required.entrySet())) {
                String catalyst = requirement.getKey();
                int already = expanded.getOrDefault(catalyst, 0);
                int copies = requirement.getValue() - already;
                if (copies <= 0) {
                    continue;
                }
                expanded.put(catalyst, requirement.getValue());
                changed = true;
                RawExpansion production = expandRawUnit(catalyst, graph, memo, depthMemo, new HashSet<>());
                for (var entry : production.raw().entrySet()) {
                    raw.merge(entry.getKey(), entry.getValue() * copies, Double::sum);
                }
                mergeCatalysts(required, production.catalysts());
            }
        }
    }

    private static void mergeCatalysts(Map<String, Integer> into, Map<String, Integer> from) {
        for (var entry : from.entrySet()) {
            into.merge(entry.getKey(), entry.getValue(), Math::max);
        }
    }

    /** Raw leaves needed to craft one unit of {@code ref}, with reusable
     *  catalyst copy requirements recorded separately rather than expanded inline. */
    private static RawExpansion expandRawUnit(String ref, Graph graph,
            Map<String, RawExpansion> memo, Map<String, Integer> depthMemo, Set<String> visiting) {
        RawExpansion memoized = memo.get(ref);
        if (memoized != null) {
            return memoized;
        }
        if (ref.startsWith("mc:")) {
            return RawExpansion.single("vanilla:" + displayRef(ref));
        }
        String leafKind = graph.leafKinds().get(ref);
        if (leafKind != null) {
            return RawExpansion.single(leafKind + ":" + displayRef(ref));
        }
        if (!visiting.add(ref)) {
            return RawExpansion.unresolved(ref); // defensive cut; depth ordering should already prevent cycles
        }
        Edge edge = graph.choices().get(ref);
        if (edge == null) {
            visiting.remove(ref);
            return RawExpansion.unresolved(ref);
        }
        int outputCount = 1;
        for (Counted output : edge.outputs()) {
            if (output.ref().equals(ref)) {
                outputCount = Math.max(1, output.count());
                break;
            }
        }
        double inputAmount = 100.0 / Math.max(1, edge.chance()) / outputCount;
        Map<String, Double> expandedRaw = new LinkedHashMap<>();
        Map<String, Integer> catalysts = new LinkedHashMap<>();
        for (Counted catalyst : edge.catalysts()) {
            catalysts.merge(catalyst.ref(), catalyst.count(), Math::max);
        }
        for (Counted input : edge.inputs()) {
            if (isCatalyst(input.ref())) {
                catalysts.merge(input.ref(), input.count(), Math::max);
                continue;
            }
            double scale = inputAmount * input.count();
            if (recipeDepth(input.ref(), graph, depthMemo, new HashSet<>())
                    >= recipeDepth(ref, graph, depthMemo, new HashSet<>())) {
                // Recipe depth is the selected first-acquisition order. Using the
                // solver's cost depth here is order-dependent once reusable
                // catalysts participate in a cycle: it can make a lower casing
                // look as deep as the higher casing it feeds and drop the entire
                // consumed casing chain from the raw expansion. A dependency
                // that does not descend in the selected recipe graph is a cyclic
                // back-edge, not part of the first acquisition plan.
                expandedRaw.merge("unresolved:" + displayRef(input.ref()), scale, Double::sum);
                continue;
            }
            RawExpansion nested = expandRawUnit(input.ref(), graph, memo, depthMemo, visiting);
            for (var entry : nested.raw().entrySet()) {
                expandedRaw.merge(entry.getKey(), entry.getValue() * scale, Double::sum);
            }
            mergeCatalysts(catalysts, nested.catalysts());
        }
        visiting.remove(ref);
        RawExpansion out = new RawExpansion(Map.copyOf(expandedRaw), Map.copyOf(catalysts));
        memo.put(ref, out);
        return out;
    }

    private static boolean isCatalyst(String ref) {
        return ref.startsWith("sf:")
                && com.slimefun.fabric.crafting.Machines.isNonConsumed(ref.substring(3));
    }

    private static Extraction extract() {
        List<Edge> edges = new ArrayList<>();
        Map<String, String> leafKinds = new LinkedHashMap<>();
        Set<String> largeOutputs = largePatternOutputs();
        addGridRecipes(edges, leafKinds, largeOutputs);
        addMachineRecipes(edges, leafKinds, largeOutputs);
        addLiteXpansionCustomRecipes(edges);
        addGalactifunSalvagerRecipes(edges);
        addMegastructureRecipes(edges);
        addWorkbenchRecipes(edges);
        addSingularityRecipes(edges);
        addChemistryDecay(edges);
        addChemistryDissolution(edges);
        addSpecialAcquisitionLeaves(leafKinds);
        addGeoLeaves(leafKinds);
        return new Extraction(List.copyOf(edges), Map.copyOf(leafKinds));
    }

    private static void addGridRecipes(List<Edge> edges, Map<String, String> leafKinds,
            Set<String> largeOutputs) {
        if (SlimefunData.recipes == null) {
            return;
        }
        for (JsonElement el : SlimefunData.recipes) {
            JsonObject recipe = el.getAsJsonObject();
            String type = recipe.has("type") ? recipe.get("type").getAsString() : "?";
            if ("GUIDE".equals(type) || "TINKERS_DUMMY".equals(type) || !recipe.has("grid")
                    || (recipe.has("guideOnly") && recipe.get("guideOnly").getAsBoolean())) {
                continue;
            }
            List<Counted> inputs = new ArrayList<>();
            for (JsonElement cell : recipe.getAsJsonArray("grid")) {
                Counted input = typedCounted(cell);
                if (input != null) {
                    inputs.add(input);
                }
            }
            List<Counted> outputs = new ArrayList<>();
            for (String field : new String[] {"out", "out2", "out3"}) {
                if (recipe.has(field)) {
                    Counted output = outputCounted(recipe.get(field), recipe, field);
                    if (output != null) {
                        outputs.add(output);
                    }
                }
            }
            outputs.removeIf(output -> largeOutputs.contains(output.ref()));
            if (outputs.isEmpty()) {
                continue;
            }
            // RTG recipe-table rows are guide displays of fuels/decay chains, not
            // production recipes. Real RTG conversion is the chemistry decay edge below.
            if (type.startsWith("RTG_")) {
                continue;
            }
            if (isDropType(type)) {
                for (Counted output : outputs) {
                    leafKinds.putIfAbsent(output.ref(), "drop");
                }
                continue;
            }
            if (inputs.isEmpty()) {
                for (Counted output : outputs) {
                    leafKinds.putIfAbsent(output.ref(), "generated");
                }
                continue;
            }
            // Recipes whose type is an electric machine are represented through
            // Electric.recipesFor below, where their real seconds and machine tier
            // are known. Other types are manual/multiblock recipes with no measured time.
            if (!isElectricMachine(type)) {
                double seconds = recipe.has("seconds") ? Math.max(0, recipe.get("seconds").getAsDouble()) : 0;
                edges.add(new Edge(type, List.copyOf(inputs), List.copyOf(outputs), seconds, 0, 100));
            }
        }
    }

    private static void addMachineRecipes(List<Edge> edges, Map<String, String> leafKinds,
            Set<String> largeOutputs) {
        if (SlimefunData.electric == null || !SlimefunData.electric.has("machineConfig")) {
            return;
        }
        for (String machine : SlimefunData.electric.getAsJsonObject("machineConfig").keySet()) {
            var cfg = com.slimefun.fabric.electric.Electric.machine(machine);
            boolean guideOnlyCustom = com.slimefun.fabric.electric.Electric.isSpecialOnlyClass(
                    com.slimefun.fabric.electric.Electric.classOf(machine));
            if (cfg == null) {
                continue;
            }
            int speed = Math.max(1, cfg.speed());
            for (var recipe : com.slimefun.fabric.electric.Electric.recipesFor(machine)) {
                List<Counted> inputs = new ArrayList<>();
                for (Ingredient ingredient : recipe.in()) {
                    String ref = ingredientRef(ingredient);
                    if (ref != null) {
                        inputs.add(new Counted(ref, Math.max(1, ingredient.count())));
                    }
                }
                inputs.addAll(progressionGateInputs(machine));
                // Molecule-input dissolver rows are guide examples. Runtime instead
                // reverses the combiner recipe and picks uniformly among distinct
                // constituents; those real stochastic edges are added below.
                if ("CHEMICAL_DISSOLVER".equals(machine) && inputs.size() == 1
                        && inputs.get(0).ref().startsWith("sf:MOLECULE_")) {
                    continue;
                }
                List<Counted> outputs = new ArrayList<>();
                for (Ingredient ingredient : recipe.out()) {
                    String ref = ingredientRef(ingredient);
                    if (ref != null) {
                        outputs.add(new Counted(ref, Math.max(1, ingredient.count())));
                    }
                }
                outputs.removeIf(output -> largeOutputs.contains(output.ref()));
                if (outputs.isEmpty()) {
                    continue;
                }
                if (inputs.isEmpty()) {
                    for (Counted output : outputs) {
                        leafKinds.putIfAbsent(output.ref(), "generated");
                    }
                    continue;
                }
                // Recipe-table rows for custom special machines are guide examples,
                // not the runtime transaction. Real custom edges are modeled
                // explicitly below (or omitted when their output is irrelevant).
                if (guideOnlyCustom) {
                    continue;
                }
                double seconds = recipe.seconds() / (double) speed;
                double energy = cfg.energy() * seconds * 2;
                edges.add(new Edge("machine:" + machine, List.copyOf(inputs), List.copyOf(outputs),
                        seconds, energy, recipe.chance()));
            }
        }
    }

    /** Galactifun's salvager rolls one randomized bundle per relic. Model the
     *  exact expectation over two independent operations so the progression
     *  audit sees the real renewable component source without pretending the
     *  low-probability optional outputs are guaranteed. Required ranges are
     *  uniform: solar relics average 3.5 silicon + 2 panels, satellite relics
     *  average 3.5 heavy-duty sheets + 2 space-grade plates + 1 circuit board.
     *  Runtime analysis takes 240 Slimefun ticks (120s) per relic. */
    private static void addGalactifunSalvagerRecipes(List<Edge> edges) {
        var salvager = com.slimefun.fabric.electric.Electric.machine("GF_TECHNOLOGICAL_SALVAGER");
        if (salvager == null) {
            return;
        }
        double seconds = 240;
        double energy = salvager.energy() * seconds * 2;
        edges.add(new Edge("machine:GF_TECHNOLOGICAL_SALVAGER",
                List.of(new Counted(canonicalLooseRef("GF_BROKEN_SOLAR_PANEL_RELIC"), 2)),
                List.of(new Counted(canonicalLooseRef("SILICON"), 7),
                        new Counted(canonicalLooseRef("SOLAR_PANEL"), 4)),
                seconds, energy, 100));
        edges.add(new Edge("machine:GF_TECHNOLOGICAL_SALVAGER",
                List.of(new Counted(canonicalLooseRef("GF_FALLEN_SATELLITE_RELIC"), 2)),
                List.of(new Counted(canonicalLooseRef("GF_HEAVY_DUTY_SHEET"), 7),
                        new Counted(canonicalLooseRef("GF_SPACE_GRADE_PLATE"), 4),
                        new Counted(canonicalLooseRef("BASIC_CIRCUIT_BOARD"), 2)),
                seconds, energy, 100));
    }

    /** LiteXpansion's custom machine loops do not use their guide recipe rows.
     *  Recycler accepts any one item and produces one scrap after 5s; cobblestone
     *  is the representative cheapest vanilla input. Mass Fabricator consumes one
     *  scrap on each of 200 progress ticks before emitting one UU-Matter. */
    private static void addLiteXpansionCustomRecipes(List<Edge> edges) {
        var recycler = com.slimefun.fabric.electric.Electric.machine("SCRAP_MACHINE");
        if (recycler != null) {
            List<Counted> inputs = new ArrayList<>();
            inputs.add(new Counted(vanillaRef("cobblestone"), 1));
            inputs.addAll(progressionGateInputs("SCRAP_MACHINE"));
            edges.add(new Edge("machine:SCRAP_MACHINE", List.copyOf(inputs),
                    List.of(new Counted(canonicalLooseRef("SCRAP"), 1)),
                    5, recycler.energy() * 10, 100));
        }
        var fabricator = com.slimefun.fabric.electric.Electric.machine("MASS_FABRICATOR_MACHINE");
        if (fabricator != null) {
            List<Counted> inputs = new ArrayList<>();
            inputs.add(new Counted(canonicalLooseRef("SCRAP"), 200));
            inputs.addAll(progressionGateInputs("MASS_FABRICATOR_MACHINE"));
            edges.add(new Edge("machine:MASS_FABRICATOR_MACHINE", List.copyOf(inputs),
                    List.of(new Counted(canonicalLooseRef("UU_MATTER"), 1)),
                    100, fabricator.energy() * 200, 100));
        }
    }

    private static void addMegastructureRecipes(List<Edge> edges) {
        try (var in = PacingReport.class.getResourceAsStream("/slimefun/horizons/structures.json")) {
            if (in == null) {
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var structure : root.entrySet()) {
                if (!structure.getValue().isJsonObject()
                        || !structure.getValue().getAsJsonObject().has("recipes")) {
                    continue;
                }
                for (JsonElement el : structure.getValue().getAsJsonObject().getAsJsonArray("recipes")) {
                    JsonObject recipe = el.getAsJsonObject();
                    if (!recipe.has("in") || !recipe.has("out")) {
                        continue;
                    }
                    List<Counted> catalysts = new ArrayList<>();
                    if (structure.getValue().getAsJsonObject().has("casing")) {
                        JsonObject structureDef = structure.getValue().getAsJsonObject();
                        String casing = structureDef.get("casing").getAsString();
                        catalysts.add(new Counted(canonicalLooseRef(casing),
                                requiredCasingCount(structureDef, casing)));
                    }
                    edges.add(new Edge("megastructure:" + structure.getKey(),
                            List.of(new Counted(canonicalLooseRef(recipe.get("in").getAsString()),
                                    Math.max(1, recipe.get("cost").getAsInt()))),
                            List.of(new Counted(canonicalLooseRef(recipe.get("out").getAsString()), 1)),
                            0, 0, 100, List.copyOf(catalysts)));
                }
            }
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Pacing report could not read horizons/structures.json", e);
        }
    }

    /** Required physical casing cells in a structure pattern. Optional casing
     *  cells increase parallelism but are not part of the minimum first-build cost. */
    private static int requiredCasingCount(JsonObject structure, String casing) {
        Set<Character> required = new HashSet<>();
        if (structure.has("legend") && structure.get("legend").isJsonObject()) {
            for (var entry : structure.getAsJsonObject("legend").entrySet()) {
                if (entry.getKey().length() != 1 || !entry.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject cell = entry.getValue().getAsJsonObject();
                if (cell.has("sf") && casing.equals(cell.get("sf").getAsString())
                        && (!cell.has("optional") || !cell.get("optional").getAsBoolean())) {
                    required.add(entry.getKey().charAt(0));
                }
            }
        }
        int count = 0;
        if (structure.has("layers") && structure.get("layers").isJsonArray()) {
            for (JsonElement layer : structure.getAsJsonArray("layers")) {
                if (!layer.isJsonArray()) {
                    continue;
                }
                for (JsonElement row : layer.getAsJsonArray()) {
                    String text = row.getAsString();
                    for (int i = 0; i < text.length(); i++) {
                        if (required.contains(text.charAt(i))) {
                            count++;
                        }
                    }
                }
            }
        }
        return Math.max(1, count);
    }

    /** Outputs with a real large-pattern recipe. Their 3x3 recipe-table rows are
     *  abbreviated guide previews and must not be chosen as cheaper production paths. */
    private static Set<String> largePatternOutputs() {
        Set<String> out = new HashSet<>();
        if (SlimefunData.items == null) {
            return out;
        }
        for (var item : SlimefunData.items.entrySet()) {
            if (!item.getValue().isJsonObject()) {
                continue;
            }
            JsonObject def = item.getValue().getAsJsonObject();
            for (String field : new String[] {"infinityWorkbench", "assembly6"}) {
                if (!def.has(field) || !def.get(field).isJsonObject()) {
                    continue;
                }
                JsonObject book = def.getAsJsonObject(field);
                JsonObject recipes = book.has("recipes") && book.get("recipes").isJsonObject()
                        ? book.getAsJsonObject("recipes")
                        : book.has("patterns") && book.get("patterns").isJsonObject()
                        ? book.getAsJsonObject("patterns") : null;
                if (recipes != null) {
                    for (String output : recipes.keySet()) {
                        out.add(canonicalLooseRef(output));
                    }
                }
            }
        }
        return out;
    }

    private static void addWorkbenchRowInputs(String row, JsonObject key, List<Counted> inputs) {
        for (char c : row.toCharArray()) {
            JsonElement ref = key.get(String.valueOf(c));
            if (ref == null) {
                continue;
            }
            String input = explicitRef(ref.getAsString());
            if (input != null) {
                inputs.add(new Counted(input, 1));
            }
        }
    }

    private static void addWorkbenchRecipes(List<Edge> edges) {
        if (SlimefunData.items == null) {
            return;
        }
        for (var item : SlimefunData.items.entrySet()) {
            if (!item.getValue().isJsonObject()) {
                continue;
            }
            JsonObject def = item.getValue().getAsJsonObject();
            for (String field : new String[] {"infinityWorkbench", "assembly6"}) {
                if (!def.has(field) || !def.get(field).isJsonObject()) {
                    continue;
                }
                JsonObject book = def.getAsJsonObject(field);
                if (!book.has("key") || (!book.has("recipes") && !book.has("patterns"))) {
                    continue;
                }
                JsonObject key = book.getAsJsonObject("key");
                JsonObject recipes = book.has("recipes")
                        ? book.getAsJsonObject("recipes") : book.getAsJsonObject("patterns");
                for (var recipe : recipes.entrySet()) {
                    List<Counted> inputs = new ArrayList<>();
                    if (recipe.getValue().isJsonArray()) {
                        for (JsonElement row : recipe.getValue().getAsJsonArray()) {
                            addWorkbenchRowInputs(row.getAsString(), key, inputs);
                        }
                    } else {
                        addWorkbenchRowInputs(recipe.getValue().getAsString(), key, inputs);
                    }
                    if (!inputs.isEmpty()) {
                        inputs.addAll(progressionGateInputs(item.getKey()));
                        edges.add(new Edge(field, List.copyOf(inputs),
                                List.of(new Counted(canonicalLooseRef(recipe.getKey()), 1)), 0, 0, 100));
                    }
                }
            }
        }
    }

    /** Data-driven Singularity Constructor recipes live outside machineRecipes:
     *  one singularity costs the configured number of input items. At speed 1
     *  the constructor consumes one item per half-second tick; the Infinity
     *  Constructor consumes 64. Cheapest selection naturally prefers the faster
     *  machine when resource cost ties. */
    private static void addSingularityRecipes(List<Edge> edges) {
        for (var material : InfinityExpansionMechanics.singularityMaterials().values()) {
            String input = material.input().contains(":")
                    ? vanillaRef(material.input()) : canonicalLooseRef(material.input());
            String output = canonicalLooseRef(material.name() + "_SINGULARITY");
            for (String machine : new String[] {"SINGULARITY_CONSTRUCTOR", "INFINITY_CONSTRUCTOR"}) {
                var cfg = com.slimefun.fabric.electric.Electric.machine(machine);
                if (cfg == null) {
                    continue;
                }
                double ticks = Math.ceil(material.cost() / (double) Math.max(1, cfg.speed()));
                double seconds = ticks * 0.5;
                List<Counted> inputs = new ArrayList<>();
                inputs.add(new Counted(input, material.cost()));
                inputs.addAll(progressionGateInputs(machine));
                edges.add(new Edge("machine:" + machine,
                        List.copyOf(inputs),
                        List.of(new Counted(output, 1)),
                        seconds, cfg.energy() * ticks, 100));
            }
        }
    }

    /** SlimeChem's dissolver reverses combiner recipes at runtime: one molecule
     *  is consumed and one uniformly chosen distinct constituent is emitted. The
     *  recipe table contains only one example row per molecule, so model the real
     *  fan-out here instead of treating that example as deterministic. */
    private static void addChemistryDissolution(List<Edge> edges) {
        if (SlimefunData.recipes == null) {
            return;
        }
        var cfg = com.slimefun.fabric.electric.Electric.machine("CHEMICAL_DISSOLVER");
        double seconds = cfg == null ? 0.5 : 0.5 / Math.max(1, cfg.speed());
        double energy = cfg == null ? 0 : cfg.energy() * seconds * 2;
        for (JsonElement el : SlimefunData.recipes) {
            JsonObject recipe = el.getAsJsonObject();
            if (!"CHEMICAL_COMBINER".equals(recipe.has("type") ? recipe.get("type").getAsString() : "")
                    || !recipe.has("grid") || !recipe.has("out")) {
                continue;
            }
            Counted molecule = outputCounted(recipe.get("out"), recipe, "out");
            if (molecule == null) {
                continue;
            }
            Map<String, Integer> constituents = new LinkedHashMap<>();
            for (JsonElement cell : recipe.getAsJsonArray("grid")) {
                Counted input = typedCounted(cell);
                if (input != null) {
                    constituents.putIfAbsent(input.ref(), Math.max(1, input.count()));
                }
            }
            if (constituents.isEmpty()) {
                continue;
            }
            int chance = Math.max(1, (int) Math.round(100.0 / constituents.size()));
            for (var constituent : constituents.entrySet()) {
                edges.add(new Edge("machine:CHEMICAL_DISSOLVER",
                        List.of(new Counted(molecule.ref(), 1)),
                        List.of(new Counted(constituent.getKey(), constituent.getValue())),
                        seconds, energy, chance));
            }
        }
    }

    /** SlimeChem RTGs convert one radioactive isotope into its data-driven decay
     *  product after the configured tick count. The RTG is a generator, so the
     *  conversion itself has time but no consumed energy cost. */
    private static void addChemistryDecay(List<Edge> edges) {
        try (var in = PacingReport.class.getResourceAsStream("/slimefun/addons/slimechem.json")) {
            if (in == null) {
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!root.has("chemistry") || !root.getAsJsonObject("chemistry").has("isotopes")) {
                return;
            }
            for (var entry : root.getAsJsonObject("chemistry").getAsJsonObject("isotopes").entrySet()) {
                JsonObject isotope = entry.getValue().getAsJsonObject();
                if (!isotope.has("product")) {
                    continue;
                }
                double seconds = Math.max(1, isotope.get("ticks").getAsInt()) * 0.5;
                List<Counted> outputs = new ArrayList<>();
                outputs.add(new Counted(canonicalLooseRef(isotope.get("product").getAsString()), 1));
                // RTG_2 captures the upstream decay particles as by-products. They
                // matter to progression: neutron capture is the practical route to
                // heavy hydrogen isotopes.
                if (isotope.has("particles")) {
                    for (JsonElement particle : isotope.getAsJsonArray("particles")) {
                        JsonObject p = particle.getAsJsonObject();
                        outputs.add(new Counted(canonicalLooseRef(p.get("sf").getAsString()),
                                Math.max(1, p.has("count") ? p.get("count").getAsInt() : 1)));
                    }
                }
                edges.add(new Edge("rtg-decay",
                        List.of(new Counted(canonicalLooseRef(entry.getKey()), 1)),
                        List.copyOf(outputs), seconds, 0, 100));
            }
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Pacing report could not read SlimeChem decay data", e);
        }
    }

    /** Acquisition sources implemented as mechanics rather than recipe-table rows.
     *  Quirps are generated over time by the Quirp Oscillator; condensed souls and
     *  filled soul jars are kill/drop acquisitions. Counting one raw unit avoids
     *  treating these real world interactions as free while keeping them in the
     *  explicitly requested vanilla/GEO/drop input model. */
    private static void addSpecialAcquisitionLeaves(Map<String, String> leafKinds) {
        for (String id : new String[] {"QUIRP_UP", "QUIRP_DOWN", "QUIRP_LEFT", "QUIRP_RIGHT"}) {
            leafKinds.putIfAbsent(canonicalLooseRef(id), "generated");
        }
        leafKinds.putIfAbsent(canonicalLooseRef("AV_CONDENSED_SOUL"), "drop");
        if (SlimefunData.items != null) {
            for (String id : SlimefunData.items.keySet()) {
                if (id.startsWith("FILLED_") && id.endsWith("_SOUL_JAR")) {
                    leafKinds.putIfAbsent(canonicalLooseRef(id), "drop");
                }
            }
        }
    }

    private static void addGeoLeaves(Map<String, String> leafKinds) {
        for (var resource : com.slimefun.fabric.gps.GeoResources.all().values()) {
            leafKinds.putIfAbsent(canonicalLooseRef(resource.itemId()), "geo");
        }
        try (var in = PacingReport.class.getResourceAsStream("/slimefun/geo_resources.json")) {
            if (in == null) {
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String key : root.keySet()) {
                leafKinds.putIfAbsent(canonicalLooseRef(root.getAsJsonObject(key).get("item").getAsString()),
                        "geo");
            }
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Pacing report could not read geo_resources.json", e);
        }
    }

    /** The smallest seal gate common to every craftable producer of a machine.
     *  Machine ownership is capital infrastructure rather than a consumed input;
     *  recording only its progression gate keeps machine recipes ordered without
     *  charging the whole machine for every craft. If any producer is ungated,
     *  the machine is ungated for pacing purposes. */
    private static List<Counted> progressionGateInputs(String machine) {
        if (SlimefunData.recipes == null) {
            return List.of();
        }
        boolean sawProducer = false;
        int easiestTier = Integer.MAX_VALUE;
        String easiest = null;
        for (JsonElement el : SlimefunData.recipes) {
            JsonObject recipe = el.getAsJsonObject();
            if (!recipe.has("out") || !recipe.get("out").isJsonPrimitive()
                    || !machine.equals(recipe.get("out").getAsString()) || !recipe.has("grid")
                    || (recipe.has("guideOnly") && recipe.get("guideOnly").getAsBoolean())) {
                continue;
            }
            sawProducer = true;
            int highestTier = -1;
            String highest = null;
            for (JsonElement cell : recipe.getAsJsonArray("grid")) {
                Counted input = typedCounted(cell);
                if (input != null && isCatalyst(input.ref())) {
                    String id = input.ref().substring(3);
                    int tier = Ingredient.sealTier(id);
                    if (tier > highestTier) {
                        highestTier = tier;
                        highest = id;
                    }
                }
            }
            if (highest == null) {
                return List.of();
            }
            if (highestTier < easiestTier) {
                easiestTier = highestTier;
                easiest = highest;
            }
        }
        if (sawProducer) {
            return easiest != null ? List.of(new Counted(canonicalLooseRef(easiest), 1)) : List.of();
        }
        // Infinity/Assembly workbench products inherit the gate of the workbench
        // itself (notably INFINITY_CONSTRUCTOR, which has no 3x3 recipe-table craft).
        if (SlimefunData.items != null) {
            for (var item : SlimefunData.items.entrySet()) {
                if (!item.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject def = item.getValue().getAsJsonObject();
                for (String field : new String[] {"infinityWorkbench", "assembly6"}) {
                    if (def.has(field) && def.get(field).isJsonObject()
                            && def.getAsJsonObject(field).has("recipes")
                            && def.getAsJsonObject(field).getAsJsonObject("recipes").has(machine)) {
                        return progressionGateInputs(item.getKey());
                    }
                }
            }
        }
        return List.of();
    }

    private static boolean isElectricMachine(String type) {
        return SlimefunData.electric != null && SlimefunData.electric.has("machineConfig")
                && SlimefunData.electric.getAsJsonObject("machineConfig").has(type);
    }

    private static Counted typedCounted(JsonElement element) {
        if (!element.isJsonObject()) {
            return null;
        }
        JsonObject object = element.getAsJsonObject();
        String ref = null;
        if (object.has("sf")) {
            ref = "sf:" + object.get("sf").getAsString();
        } else if (object.has("item")) {
            ref = vanillaRef(object.get("item").getAsString());
        }
        return ref == null ? null : new Counted(canonicalLooseRef(ref),
                Math.max(1, object.has("count") ? object.get("count").getAsInt() : 1));
    }

    private static Counted outputCounted(JsonElement element, JsonObject recipe, String field) {
        if (element.isJsonPrimitive()) {
            int count = "out".equals(field) && recipe.has("outCount") ? recipe.get("outCount").getAsInt() : 1;
            return new Counted("sf:" + element.getAsString(), Math.max(1, count));
        }
        if (!element.isJsonObject()) {
            return null;
        }
        Counted counted = typedCounted(element);
        if (counted != null || !"out".equals(field)) {
            return counted;
        }
        return null;
    }

    private static String ingredientRef(Ingredient ingredient) {
        if (ingredient.sfId() != null) {
            return canonicalLooseRef("sf:" + ingredient.sfId());
        }
        var id = BuiltInRegistries.ITEM.getKey(ingredient.item());
        return id == null ? null : "mc:" + id;
    }

    /** Explicit workbench key references use minecraft: for vanilla and bare ids for sf items. */
    private static String explicitRef(String ref) {
        if (ref.startsWith("minecraft:")) {
            return "mc:" + ref.toLowerCase(Locale.ROOT);
        }
        return canonicalLooseRef(ref);
    }

    /** Loose data reference: existing sf ids win; otherwise vanilla ids are namespaced. */
    private static String canonicalLooseRef(String ref) {
        if (ref.startsWith("sf:") || ref.startsWith("mc:")) {
            if (ref.startsWith("sf:") && SlimefunItems.get(ref.substring(3)) == null) {
                return vanillaRef(ref.substring(3));
            }
            return ref;
        }
        if (SlimefunItems.get(ref) != null) {
            return "sf:" + ref;
        }
        return vanillaRef(ref);
    }

    private static String vanillaRef(String ref) {
        String normalized = ref.toLowerCase(Locale.ROOT);
        if (!normalized.contains(":")) {
            normalized = "minecraft:" + normalized;
        }
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(normalized));
        return item == null ? "mc:" + normalized : "mc:" + BuiltInRegistries.ITEM.getKey(item);
    }

    private static boolean isDropType(String type) {
        return type.contains("DROP") || type.startsWith("GEO") || type.startsWith("HARVEST")
                || type.contains("FISHING") || "BREAKING_GRASS".equals(type)
                || "METEOR_ATTRACTOR".equals(type) || "BUCKETING".equals(type);
    }

    private static String markdown(Report report, Config config, Graph graph) {
        StringBuilder out = new StringBuilder();
        out.append("# Horizons progression pacing audit\n\n");
        out.append("Cost model: vanilla items, GEO resources, drops and empty-input generated ");
        out.append("outputs are raw acquisition units. Consumed recipe inputs are flattened by count ");
        out.append("through the cheapest finite real recipe path. Horizons seals are reusable catalysts ");
        out.append("in gated crafts but consumed by Ancient Altar rituals. Machine seconds use ");
        out.append("`seconds / speed`; energy uses configured draw per half-second Slimefun tick. ");
        out.append("Megastructure and manual-station processing time is not modeled when the data ");
        out.append("has no timing source. Depth is the longest selected recipe dependency chain; ");
        out.append("cyclic back-edges are not counted.\n\n");
        out.append("Step bounds: minimum ").append(format(config.minStepRatio()))
                .append("x, maximum ").append(format(config.maxStepRatio())).append("x.\n\n");
        out.append("| Milestone | Raw progression cost | Step | Depth | Machine s | Energy J | Largest raw inputs |\n");
        out.append("|---|---:|---:|---:|---:|---:|---|\n");
        for (Row row : report.rows()) {
            out.append("| `").append(row.id()).append("` | ")
                    .append(format(row.progressionCost())).append(" | ")
                    .append(row.stepRatio() == null ? "—" : format(row.stepRatio()) + "x").append(" | ")
                    .append(row.depth() >= Integer.MAX_VALUE / 4 ? "—" : row.depth()).append(" | ")
                    .append(format(row.machineSeconds())).append(" | ")
                    .append(format(row.energy())).append(" | ")
                    .append(topInputs(row.rawInputs())).append(" |\n");
        }
        out.append('\n');
        if (report.violations().isEmpty()) {
            out.append("Curve check: **pass** — every consecutive step is monotonic and inside the configured bounds.\n");
        } else {
            out.append("Curve check: **fail**\n\n");
            for (String violation : report.violations()) {
                out.append("- ").append(violation).append('\n');
            }
        }
        out.append("\n## The Still Path\n\n");
        out.append("Insight days are the rank's Insight cost over the daily base budget of ");
        out.append(format(config.stillDailyInsight()));
        out.append(" — a floor measure, since sanctuary multipliers shorten the real time. ");
        out.append("Material cost flattens the renunciation set plus the seat seal for ranks, ");
        out.append("or core, seal and fixtures for sanctuaries. Steps must steepen and stay inside [");
        out.append(format(config.stillMinStep())).append("x, ").append(format(config.stillMaxStep())).append("x].\n\n");
        out.append("| Ladder step | Kind | Material cost | Insight days | Material step | Insight step | Uncraftable |\n");
        out.append("|---|---|---:|---:|---:|---:|---|\n");
        for (StillRow row : report.stillRows()) {
            out.append("| ").append(row.id()).append(" | ").append(row.kind()).append(" | ")
                    .append(row.materialCost() >= 1.0e90 ? "—" : format(row.materialCost())).append(" | ")
                    .append(row.insightDays() > 0 ? format(row.insightDays()) : "—").append(" | ")
                    .append(row.materialStep() == null ? "—" : format(row.materialStep()) + "x").append(" | ")
                    .append(row.insightStep() == null ? "—" : format(row.insightStep()) + "x").append(" | ")
                    .append(row.uncraftable().isEmpty() ? "—" : String.join(", ", row.uncraftable())).append(" |\n");
        }
        out.append('\n');
        out.append("\n## Direct input acquisition costs\n\n");
        Map<String, Aggregate> directMemo = new HashMap<>();
        for (Row row : report.rows()) {
            out.append("- `").append(row.id()).append("`: ")
                    .append(directInputCosts(row.id(), graph, directMemo)).append('\n');
        }
        if (!report.observedRows().isEmpty()) {
            out.append("\n## Off-ladder capstone seal costs\n\n");
            out.append("These post-Infinity seals are one-time World Engine attunement offerings rather than ");
            out.append("ladder gates, so they are measured here but excluded from the ladder step-ratio curve.\n\n");
            out.append("| Seal | Raw cost | Depth | Machine s | Energy J |\n");
            out.append("|---|---:|---:|---:|---:|\n");
            for (Row row : report.observedRows()) {
                out.append("| `").append(row.id()).append("` | ")
                        .append(format(row.progressionCost())).append(" | ")
                        .append(row.depth()).append(" | ")
                        .append(format(row.machineSeconds())).append(" | ")
                        .append(format(row.energy())).append(" |\n");
            }
        }
        out.append("\n## Resolution diagnostics\n\n");
        for (Row row : report.rows()) {
            if (row.progressionCost() < INFINITE / 2) {
                continue;
            }
            out.append("- `").append(row.id()).append("`: ").append(inputDiagnostics(row.id(), graph))
                    .append("; unresolved prerequisites ").append(unresolvedPrerequisites(
                            canonicalLooseRef(row.id()), graph, 18))
                    .append("; dependency cycle ").append(dependencyCycle(
                            canonicalLooseRef(row.id()), graph)).append('\n');
        }
        out.append("\n_Note: the Infinity Expansion item id is `INFINITE_INGOT` (the upstream spelling), ");
        out.append("not `INFINITY_INGOT`._\n");
        return out.toString();
    }

    private static List<String> dependencyCycle(String ref, Graph graph) {
        return findCycle(ref, graph, new ArrayList<>(), new HashSet<>());
    }

    private static List<String> findCycle(String ref, Graph graph, List<String> path,
            Set<String> visiting) {
        if (graph.cost(ref).finite()) {
            return List.of();
        }
        int prior = path.indexOf(ref);
        if (prior >= 0) {
            List<String> cycle = new ArrayList<>(path.subList(prior, path.size()));
            cycle.add(ref);
            return cycle.stream().map(PacingReport::displayRef).toList();
        }
        if (!visiting.add(ref)) {
            return List.of();
        }
        path.add(ref);
        for (Edge edge : graph.producers().getOrDefault(ref, List.of())) {
            for (Counted input : edge.inputs()) {
                if (!isCatalyst(input.ref()) && !graph.cost(input.ref()).finite()) {
                    List<String> cycle = findCycle(input.ref(), graph, path, visiting);
                    if (!cycle.isEmpty()) {
                        return cycle;
                    }
                }
            }
        }
        path.remove(path.size() - 1);
        visiting.remove(ref);
        return List.of();
    }

    private static Set<String> unresolvedPrerequisites(String ref, Graph graph, int limit) {
        Set<String> out = new LinkedHashSet<>();
        collectUnresolved(ref, graph, out, new HashSet<>(), limit);
        return out;
    }

    private static void collectUnresolved(String ref, Graph graph, Set<String> out,
            Set<String> visiting, int limit) {
        if (out.size() >= limit || graph.cost(ref).finite() || !visiting.add(ref)) {
            return;
        }
        List<Edge> producers = graph.producers().getOrDefault(ref, List.of());
        if (producers.isEmpty()) {
            out.add(displayRef(ref));
        } else {
            for (Edge edge : producers) {
                for (Counted input : edge.inputs()) {
                    if (!isCatalyst(input.ref()) && !graph.cost(input.ref()).finite()) {
                        collectUnresolved(input.ref(), graph, out, visiting, limit);
                    }
                }
            }
        }
        visiting.remove(ref);
    }

    private static String directInputCosts(String id, Graph graph, Map<String, Aggregate> memo) {
        for (JsonElement el : SlimefunData.recipes) {
            JsonObject recipe = el.getAsJsonObject();
            if (!recipe.has("out") || !recipe.get("out").isJsonPrimitive()
                    || !id.equals(recipe.get("out").getAsString()) || !recipe.has("grid")) {
                continue;
            }
            List<String> parts = new ArrayList<>();
            for (JsonElement cell : recipe.getAsJsonArray("grid")) {
                Counted input = typedCounted(cell);
                if (input == null) {
                    continue;
                }
                Aggregate aggregate = aggregate(input.ref(), graph, memo, new HashSet<>());
                parts.add(displayRef(input.ref()) + (input.count() > 1 ? "x" + input.count() : "")
                        + "=" + format(graph.cost(input.ref()).resource())
                        + "/" + format(aggregate.resource()));
            }
            return String.join(", ", parts);
        }
        return "no recipe-table grid";
    }

    private static String inputDiagnostics(String id, Graph graph) {
        List<String> parts = new ArrayList<>();
        for (JsonElement el : SlimefunData.recipes) {
            JsonObject recipe = el.getAsJsonObject();
            if (!recipe.has("out") || !recipe.get("out").isJsonPrimitive()
                    || !id.equals(recipe.get("out").getAsString()) || !recipe.has("grid")) {
                continue;
            }
            List<String> missing = new ArrayList<>();
            List<String> present = new ArrayList<>();
            for (JsonElement cell : recipe.getAsJsonArray("grid")) {
                Counted input = typedCounted(cell);
                if (input == null || isCatalyst(input.ref())) {
                    continue;
                }
                Cost cost = graph.cost(input.ref());
                String label = displayRef(input.ref());
                if (!cost.finite()) {
                    label += "(producers=" + graph.producers().getOrDefault(input.ref(), List.of()).size();
                    List<Edge> producers = graph.producers().getOrDefault(input.ref(), List.of());
                    if (!producers.isEmpty()) {
                        label += ": " + producers.stream().map(edge -> edge.type() + "<-" + edge.inputs().stream()
                                .map(counted -> displayRef(counted.ref()) + "x" + counted.count())
                                .toList()).toList();
                    }
                    label += ")";
                }
                (cost.finite() ? present : missing).add(label);
            }
            parts.add("missing " + (missing.isEmpty() ? "none" : missing)
                    + ", finite " + (present.isEmpty() ? "none" : present));
        }
        return parts.isEmpty() ? "no grid producer found" : String.join("; ", parts);
    }

    private static String topInputs(Map<String, Double> raw) {
        return raw.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(5)
                .map(e -> "`" + e.getKey() + "`×" + format(e.getValue()))
                .reduce((a, b) -> a + ", " + b)
                .orElse("—");
    }

    private static String displayRef(String ref) {
        int colon = ref.indexOf(':');
        return colon >= 0 ? ref.substring(colon + 1) : ref;
    }

    private static String format(double value) {
        if (!Double.isFinite(value) || value >= INFINITE / 2) {
            return "∞";
        }
        if (Math.abs(value) >= 100) {
            return String.format(Locale.ROOT, "%.0f", value);
        }
        if (Math.abs(value) >= 10) {
            return String.format(Locale.ROOT, "%.1f", value);
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
