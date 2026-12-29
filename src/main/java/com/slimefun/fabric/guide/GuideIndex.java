package com.slimefun.fabric.guide;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.electric.Electric;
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
import net.minecraft.world.item.Items;

/** One index across all disciplines. Build once, without creating any item stacks. */
public final class GuideIndex {
    record Chapter(String id, String title, Item icon, String hint, List<String> shelves) {}
    record Assembly(String station, List<String> cells) {}
    record Project(String id, String hint) {}
    record Age(String name, Item icon, String hint, List<Project> projects) {}

    static final List<Age> AGES = List.of(
            new Age("First fire", Items.FLINT_AND_STEEL, "Build a workbench, pan gravel and refine dust.", List.of(
                    new Project("ENHANCED_CRAFTING_TABLE", "Build the structure shown. Use the highlighted block."),
                    new Project("GOLD_PAN", "Pan gravel for sifted ore."),
                    new Project("ORE_WASHER", "Wash sifted ore into metal dusts."),
                    new Project("ORE_CRUSHER", "Crush raw materials to stock your workshop."),
                    new Project("SMELTERY", "Keep a fire burning under the smeltery."),
                    new Project("STEEL_INGOT", "Combine iron and carbon for the first steel."))),
            new Age("Alloys & runes", Items.BLAZE_POWDER, "Feed the same metals into tools and rituals.", List.of(
                    new Project("COMPRESSOR", "Compress coal into carbon."),
                    new Project("STEEL_PLATE", "Press steel for advanced machinery."),
                    new Project("DAMASCUS_STEEL_INGOT", "Alloy steel for energy regulators."),
                    new Project("MAGIC_LUMP_1", "Grind nether wart at the grind stone; combine four lumps at the workbench."),
                    new Project("MAGIC_WORKBENCH", "Use gold and magic lumps to build the altar."),
                    new Project("ANCIENT_ALTAR", "Set eight pedestals around the altar."),
                    new Project("BLANK_RUNE", "Crafted at the altar from stone, obsidian and magic lumps."),
                    new Project("TINKERS_SMELTERY_CORE", "Cast liquid metal into interchangeable parts."),
                    new Project("HZ_SEAL_FORGE", "Your first seal — the altar's catalyst. It opens the age of current."))),
            new Age("Current", Items.REDSTONE_TORCH, "Build a working electrical grid.", List.of(
                    new Project("BASIC_CIRCUIT_BOARD", "Recover electronics or make a circuit board."),
                    new Project("ELECTRIC_MOTOR", "Wind the motor that drives a regulator."),
                    new Project("ENERGY_REGULATOR", "Join a generator and a machine to one grid."),
                    new Project("SOLAR_GENERATOR", "Give the panel a clear view of the sky."),
                    new Project("ELECTRIC_FURNACE", "Connect a furnace for continuous smelting."),
                    new Project("ELECTRIC_DUST_WASHER", "Feed the washer from your panning line."),
                    new Project("HZ_SEAL_CURRENT", "Offer the machinery of the grid at the altar, the Seal of the Forge in hand. It opens the verdant age."))),
            new Age("Verdant", Items.OAK_SAPLING, "Tend crops, animals and engineered life.", List.of(
                    new Project("CROP_GROWTH_ACCELERATOR", "Speed the fields with a powered growth accelerator."),
                    new Project("DYNATECH_GROWTH_CHAMBER", "Grow crops indoors, no soil required."),
                    new Project("MOB_EGG_COW", "Capture a cow in a mob egg to relocate your herd."),
                    new Project("GCE_DIAMOND_CHICKEN", "Breed chickens upward through the genetic chain."),
                    new Project("CLT_PINEAPPLE", "Grow exotic trees for tropical produce."),
                    new Project("HZ_SEAL_VERDANT", "Offer the harvest at the altar, the Seal of Current in hand. It opens the age of industry."))),
            new Age("Factory floor", Items.HOPPER, "Connect production, transport and storage.", List.of(
                    new Project("ELECTRIC_ORE_GRINDER", "Process ores on the grid."),
                    new Project("ELECTRIC_PRESS", "Keep metal plates moving to the assembly line."),
                    new Project("CARGO_MANAGER", "Route materials between machines with nodes."),
                    new Project("NTW_CONTROLLER", "Use optical cables to link storage."),
                    new Project("GEO_MINER", "Survey the chunk before extracting resources."),
                    new Project("CARBON_PRESS_3", "Prepare the press for singularity construction."),
                    new Project("HZ_SEAL_INDUSTRY", "Offer the factory itself at the altar, the Verdant Seal in hand. It opens the arcane age."))),
            new Age("Arcane arts", Items.AMETHYST_SHARD, "Bind souls, sigils and living metal.", List.of(
                    new Project("CRY_ARCANE_SIGIL", "Realise a sigil at the realisation altar."),
                    new Project("AV_ILLUMIUM", "Alloy luminous metal for the magic workshop."),
                    new Project("FILLED_BLAZE_SOUL_JAR", "Catch a blaze in an empty soul jar."),
                    new Project("PIXIE_QUEEN_HEART", "Fae hearts come from the rarest wild spirits."),
                    new Project("EQUANIMOUS_GEM", "Crafted at the altar from an emerald ringed by shards."),
                    new Project("HZ_SEAL_ARCANE", "Offer the arcane artifacts at the altar, the Seal of Industry in hand. It opens the age of matter."))),
            new Age("Stillness", Items.BELL, "A parallel practice of breath, gardens and tea.", List.of(
                    new Project("STILL_CUSHION", "Consecrate a stone seat and begin the first sitting."),
                    new Project("STILL_RAKE", "Rake the sand court slowly enough to read the lines."),
                    new Project("STILL_TEA_TABLE", "Prepare ceremonial tea by hand."),
                    new Project("STILL_BELL_BRONZE", "Let the bronze bell mark practice in the garden."),
                    new Project("STILL_ALMS_BOWL", "Offer the next rank's price through the bowl."))),
            new Age("Matter", Items.NETHERITE_INGOT, "Master fission, replication and rare alloys.", List.of(
                    new Project("ENRICHED_URANIUM", "Enrich uranium in the smeltery for reactor fuel."),
                    new Project("UU_MATTER", "Fabricate universal matter from pure energy."),
                    new Project("OSMIUM_SUPERALLOY", "Smelt the densest alloy for advanced tooling."),
                    new Project("LASER_DIODE", "Smelt a diode for precision emitters."),
                    new Project("HZ_SEAL_MATTER", "Offer mastery over matter at the altar, the Arcane Seal in hand. It opens the age of orbit."))),
            new Age("Deep space", Items.SPYGLASS, "Build a launch site and a secure supply of void.", List.of(
                    new Project("GF_ASSEMBLY_TABLE", "Assemble the spacecraft from individual modules."),
                    new Project("GF_SPACE_SUIT_HELMET", "Bring a full suit and oxygen for your expedition."),
                    new Project("GF_ROCKET_TIER_ONE", "Start with a short flight out of the atmosphere."),
                    new Project("MAGSTEEL", "Smelt magsteel for the next generation of machines."),
                    new Project("VOID_HARVESTER", "Power a harvester to collect void matter."),
                    new Project("VOID_INGOT", "Process the harvest into dense ingots."),
                    new Project("HZ_SEAL_ORBIT", "Offer the fleet at the altar, the Seal of Matter in hand. It opens the void age."))),
            new Age("Void", Items.CRYING_OBSIDIAN, "Condense quirps and stabilize impossible metals.", List.of(
                    new Project("QUIRP_OSCILLATOR", "Oscillate quirps out of the void itself."),
                    new Project("STABILIZER", "Stabilize exotic matter into stable ingots."),
                    new Project("ZOT_OVERLOADER", "Overload zots upward and downward through their tiers."),
                    new Project("NTW_INTERDIMENSIONAL_PRESENCE", "Extend the network across dimensions."),
                    new Project("HZ_SEAL_VOID", "Offer the stabilized impossible at the altar, the Seal of Orbit in hand. It opens the age of infinity."))),
            new Age("Infinity", Items.END_CRYSTAL, "Condense bulk resources and forge Infinity gear.", List.of(
                    new Project("SINGULARITY_CONSTRUCTOR", "Supply the constructor with a steady stream of one material."),
                    new Project("INFINITE_INGOT", "Smelt four composite singularities with mythril and void."),
                    new Project("INFINITY_FORGE", "Arrange the ingredients on the large forge grid."),
                    new Project("INFINITY_PICKAXE", "Forge an expedition tool from Infinity materials."),
                    new Project("INFINITY_REACTOR", "Power a factory that can sustain the next stage."),
                    new Project("HZ_SEAL_INFINITY", "Offer infinity itself at the altar, the Seal of Void in hand. It opens the crucible age."))),
            new Age("The Crucible", Items.BLAST_FURNACE, "Raise the Thornium Crucible, tier by tier.", List.of(
                    new Project("HZ_THORNSTEEL_INGOT", "Smelt thornsteel for casings and coils."),
                    new Project("HZ_CASING_T1", "Casing rings shape every crucible tier."),
                    new Project("HZ_CRUCIBLE_CONTROLLER", "Build the crucible multiblock around its controller."),
                    new Project("HZ_SEAL_THORNSTEEL", "Refine the Infinity Seal with thornsteel; every later capstone builds on it."),
                    new Project("HZ_CASING_T2", "Feed the crucible what it attunes to and climb the tiers."))),
            new Age("Star lifting", Items.BEACON, "Raise the uplink, elevator and synchrotron above the world.", List.of(
                    new Project("HZ_HELIONITE_INGOT", "Smelt helionite from thornsteel, tungsten carbide and helium-3."),
                    new Project("HZ_UPLINK_CONTROLLER", "Beam power down from the swarm."),
                    new Project("HZ_ELEVATOR_BASE", "Climb a tether into orbit."),
                    new Project("HZ_SYNCHROTRON_CONTROLLER", "Spin antimatter out of island alloy."),
                    new Project("HZ_SEAL_HELION", "Raise the first stellar capstone from helionite and the Thornsteel Seal."),
                    new Project("HZ_SEAL_CRYO", "Cool the ladder through cryosteel for the elevator tier."),
                    new Project("HZ_SEAL_ISLAND", "Bind island alloy for the synchrotron tier."))),
            new Age("Genesis", Items.DRAGON_EGG, "Open the stargate, harness the black hole, seed a world.", List.of(
                    new Project("HZ_GATE_STABILIZER", "Stabilize a gate with chronosteel and qubits."),
                    new Project("HZ_PENROSE_CONTROLLER", "Extract rotation energy from the black hole."),
                    new Project("HZ_SEAL_ZOT", "Charge zot crystal for the stargate tier."),
                    new Project("HZ_SEAL_PENROSE", "Carry Hawking cells into the black-hole capstone."),
                    new Project("HZ_SEAL_GENESIS", "Weave cosmic matter around Penrose and Infinity seals."),
                    new Project("HZ_WORLD_ENGINE", "Offer all sixteen ladder seals, Forge through Genesis, to seed a genesis world."))),
            new Age("The far shore", Items.CONDUIT, "Weave starsteel, bend reality, reach the horizon.", List.of(
                    new Project("HZ_LOOM_CONTROLLER", "Weave eon crystals in the End."),
                    new Project("HZ_OMEGA_CONTROLLER", "Condense reality shards in the void."),
                    new Project("HZ_CONTINUUM_CONTROLLER", "Close causal loops in the continuum engine."),
                    new Project("HZ_HORIZON_CONTROLLER", "Reach the horizon engine, the last machine."),
                    new Project("HZ_SEAL_CONTINUUM", "A prestige proof woven from causality cores."),
                    new Project("HZ_SEAL_HORIZON", "The far-shore proof — the ladder's final seal."))));

    private record Entry(String id, String label, String code, String keywords) {}

    private static final Map<String, Assembly> ASSEMBLIES = new HashMap<>();
    private static final Map<String, Chapter> CHAPTERS = new LinkedHashMap<>();
    private static final Map<String, String> SHELF_BY_GROUP = new HashMap<>();
    private static final Map<String, Set<String>> SHELVES = new LinkedHashMap<>();
    private static final Map<String, List<SlimefunRecipes.GridRecipe>> RECIPES = new HashMap<>();
    private static final Map<String, List<SlimefunRecipes.GridRecipe>> BY_STATION = new HashMap<>();
    private static final Map<String, Set<String>> SOURCES = new HashMap<>();
    private static final Map<String, Set<String>> USES = new HashMap<>();
    private static final List<Entry> SEARCH = new ArrayList<>();

    private GuideIndex() {}

    public static List<String> validate() {
        List<String> issues = new ArrayList<>();
        for (Age age : AGES) {
            for (Project project : age.projects()) {
                if (SlimefunItems.get(project.id()) == null) issues.add("Unknown project " + project.id());
            }
        }
        Set<String> chapters = new HashSet<>();
        Set<String> shelves = new HashSet<>();
        Set<String> groups = new HashSet<>();
        for (JsonElement entry : SlimefunData.atlas) {
            var chapter = entry.getAsJsonObject();
            String id = chapter.get("id").getAsString();
            if (id.isBlank() || !chapters.add(id)) issues.add("Duplicate or empty chapter " + id);
            if (chapter.get("title").getAsString().isBlank() || chapter.get("hint").getAsString().isBlank()) {
                issues.add("Missing title or hint in " + id);
            }
            if (icon(chapter.get("icon").getAsString()) == Items.AIR) issues.add("Invalid chapter icon " + id);
            for (var shelf : chapter.getAsJsonObject("shelves").entrySet()) {
                if (shelf.getKey().isBlank() || !shelves.add(shelf.getKey())) issues.add("Invalid shelf " + shelf.getKey());
                if (shelf.getValue().getAsJsonArray().isEmpty()) issues.add("Empty shelf " + shelf.getKey());
                for (var source : shelf.getValue().getAsJsonArray()) {
                    String group = source.getAsString();
                    if (!SlimefunData.groups.has(group)) issues.add("Unknown group " + group);
                    if (!groups.add(group)) issues.add("Duplicate group " + group);
                }
            }
        }
        // Every defined group that owns visible content must land on a shelf —
        // unmapped curated groups previously hid content behind derived fallbacks.
        for (String defined : SlimefunData.groups.keySet()) {
            if (!groups.contains(defined) && ownsVisibleItems(defined)) {
                issues.add("Group " + defined + " is never shelved in the atlas");
            }
        }
        // Horizons items must stay inside the Horizons chapter; a missing group
        // drops them onto the generic misc shelf ("cells in Supplies" regression).
        String miscShelf = SHELF_BY_GROUP.get("misc");
        if (miscShelf != null) {
            for (String id : SHELVES.getOrDefault(miscShelf, Set.of())) {
                if (id.startsWith("HZ_")) issues.add("Horizons item " + id + " is shelved under " + miscShelf);
            }
        }
        if (chapters.size() != 15) issues.add("The atlas has room for fifteen chapters");
        return issues;
    }

    private static boolean ownsVisibleItems(String group) {
        for (var item : SlimefunData.items.entrySet()) {
            JsonObject def = item.getValue().getAsJsonObject();
            if (group.equals(def.has("group") ? def.get("group").getAsString() : null)
                    && !isGuideHidden(def)) return true;
        }
        for (var recipe : SlimefunRecipes.allGrid()) {
            String out = recipe.out().sfId();
            if (group.equals(recipe.group()) && out != null
                    && !isGuideHidden(SlimefunData.items.getAsJsonObject(out))) return true;
        }
        return false;
    }

    private static boolean isGuideHidden(JsonObject def) {
        return def != null && def.has("guideHidden") && def.get("guideHidden").getAsBoolean();
    }

    private static Item icon(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
    }

    public static void init() {
        ASSEMBLIES.clear();
        CHAPTERS.clear();
        SHELF_BY_GROUP.clear();
        SHELVES.clear();
        RECIPES.clear();
        BY_STATION.clear();
        SOURCES.clear();
        USES.clear();
        SEARCH.clear();
        for (var entry : SlimefunData.atlas) {
            var chapter = entry.getAsJsonObject();
            var shelves = chapter.getAsJsonObject("shelves");
            String id = chapter.get("id").getAsString();
            CHAPTERS.put(id, new Chapter(id, chapter.get("title").getAsString(),
                    icon(chapter.get("icon").getAsString()), chapter.get("hint").getAsString(),
                    List.copyOf(shelves.keySet())));
            for (var shelf : shelves.entrySet()) {
                SHELVES.put(shelf.getKey(), new LinkedHashSet<>());
                for (var group : shelf.getValue().getAsJsonArray()) {
                    SHELF_BY_GROUP.put(group.getAsString(), shelf.getKey());
                }
            }
        }
        Map<String, String> primary = new HashMap<>();
        for (var recipe : SlimefunRecipes.allGrid()) {
            BY_STATION.computeIfAbsent(recipe.type(), key -> new ArrayList<>()).add(recipe);
            String id = recipe.out().sfId();
            if (id == null || SlimefunItems.get(id) == null) continue;
            RECIPES.computeIfAbsent(id, key -> new ArrayList<>()).add(recipe);
            indexGroup(recipe.group(), id, primary);
            for (Ingredient in : recipe.grid()) {
                if (in != null) addUse(in.sfId(), id);
            }
            addUse(recipe.type(), id);
        }
        for (var structureEntry : HorizonsGuide.root().entrySet()) {
            JsonObject structure = structureEntry.getValue().getAsJsonObject();
            String controller = structure.get("controller").getAsString();
            if (SlimefunItems.get(controller) == null || !structure.has("recipes")) continue;
            for (JsonElement recipeElement : structure.getAsJsonArray("recipes")) {
                JsonObject recipe = recipeElement.getAsJsonObject();
                String output = recipe.get("out").getAsString();
                if (SlimefunItems.get(output) == null) continue;
                SOURCES.computeIfAbsent(output, key -> new LinkedHashSet<>()).add(controller);
                addUse(controller, output);
                String input = recipe.get("in").getAsString();
                if (input.indexOf(':') < 0) {
                    addUse(input, output);
                }
            }
        }
        for (var item : SlimefunItems.all()) {
            String id = item.id();
            var data = SlimefunData.items.getAsJsonObject(id);
            if (data != null && data.has("assembly6")) {
                indexAssemblyPatterns(id, data.getAsJsonObject("assembly6"));
            } else if (data != null && data.has("infinityWorkbench")) {
                indexAssemblies(id, data.getAsJsonObject("infinityWorkbench"));
            }
            if (data != null && data.has("group")) indexGroup(data.get("group").getAsString(), id, primary);
            if (!primary.containsKey(id)) indexGroup(derivedGroup(id), id, primary);
            SEARCH.add(new Entry(id, normalize(item.name().getString()), normalize(id),
                    normalize(primary.get(id))));
            for (var recipe : Electric.recipesFor(id)) {
                for (Ingredient output : recipe.out()) {
                    if (output.sfId() == null) continue;
                    SOURCES.computeIfAbsent(output.sfId(), key -> new LinkedHashSet<>()).add(id);
                    addUse(id, output.sfId());
                    for (Ingredient in : recipe.in()) addUse(in.sfId(), output.sfId());
                }
            }
        }
        // Horizons policy J2: a guide-only recipe (e.g. a Magic Workbench entry whose
        // output the fabricator actually produces) is hidden whenever another station
        // makes the same item; it only shows when it is the item's sole recipe.
        RECIPES.replaceAll((key, recipes) -> {
            boolean craftable = recipes.stream().anyMatch(recipe -> !recipe.guideOnly());
            return List.copyOf(recipes.stream()
                    .filter(recipe -> !craftable || !recipe.guideOnly()).toList());
        });
    }

    // Some assembly outputs also have an abbreviated 3×3 entry. Always show the actual
    // station layout, including empty cells and repeated inputs, from the same recipe book.
    private static void indexAssemblies(String station, com.google.gson.JsonObject book) {
        var key = book.getAsJsonObject("key");
        for (var row : book.getAsJsonObject("recipes").entrySet()) {
            var cells = new ArrayList<String>(36);
            for (char symbol : row.getValue().getAsString().replace(" ", "").toCharArray()) {
                String input = symbol == '.' ? "" : key.get(String.valueOf(symbol)).getAsString();
                cells.add(input);
                if (!input.isEmpty() && !input.startsWith("minecraft:")) addUse(input, row.getKey());
            }
            ASSEMBLIES.put(row.getKey(), new Assembly(station, List.copyOf(cells)));
            addUse(station, row.getKey());
        }
    }

    private static void indexAssemblyPatterns(String station, com.google.gson.JsonObject book) {
        var key = book.getAsJsonObject("key");
        for (var row : book.getAsJsonObject("patterns").entrySet()) {
            var cells = new ArrayList<String>(36);
            for (var line : row.getValue().getAsJsonArray()) {
                for (char symbol : line.getAsString().toCharArray()) {
                    String input = symbol == '.' ? "" : key.get(String.valueOf(symbol)).getAsString();
                    cells.add(input);
                    if (!input.isEmpty() && !input.startsWith("minecraft:")) addUse(input, row.getKey());
                }
            }
            ASSEMBLIES.put(row.getKey(), new Assembly(station, List.copyOf(cells)));
            addUse(station, row.getKey());
        }
    }

    static Assembly assembly(String id) {
        return ASSEMBLIES.get(id);
    }

    private static void indexGroup(String group, String id, Map<String, String> primary) {
        String shelf = SHELF_BY_GROUP.get(group);
        if (shelf != null) {
            SHELVES.get(shelf).add(id);
            primary.putIfAbsent(id, shelf);
        }
    }

    // Filled jars, cast parts and other stateful drops have no recipe of their own.
    private static String derivedGroup(String id) {
        if (id.endsWith("_SOUL_JAR")) return "soul_jars";
        if (id.contains("_CAST_")) return "tinkers_casts";
        if (id.startsWith("CT_")) {
            if (id.contains("SWORD") || id.contains("BOW")) return "ct_weapons";
            if (id.contains("ARMOR") || id.contains("HELMET") || id.contains("BOOTS")
                    || id.contains("CHESTPLATE") || id.contains("LEGGINGS")) return "ct_armors";
            return "ct_other";
        }
        return switch (id.split("_", 2)[0]) {
            case "SUPREME" -> "supreme_techmob";
            case "PART", "PROP" -> "tinkers_partdict";
            case "TOOL" -> "tinkers_tools";
            case "ARMOUR" -> "tinkers_armour";
            case "CLT" -> "cultivation_tools";
            case "GF" -> "gf_items";
            case "CRY" -> "cry_crystals";
            case "AV" -> "av_general";
            case "NTW" -> "ntw_tools";
            case "REACTOR" -> "electricity";
            case "MODULE" -> "warfare_power_suits";
            default -> "misc";
        };
    }

    private static void addUse(String input, String output) {
        if (input != null && !input.equals(output) && SlimefunItems.get(output) != null) {
            USES.computeIfAbsent(input, key -> new LinkedHashSet<>()).add(output);
        }
    }

    static Iterable<Chapter> chapters() {
        return CHAPTERS.values();
    }

    static Chapter chapter(String id) {
        return CHAPTERS.get(id);
    }

    static Set<String> items(String shelf) {
        return SHELVES.getOrDefault(shelf, Set.of());
    }

    static List<SlimefunRecipes.GridRecipe> byStation(String id) {
        return BY_STATION.getOrDefault(id, List.of());
    }

    static Set<String> sources(String id) {
        return SOURCES.getOrDefault(id, Set.of());
    }

    static Set<String> uses(String id) {
        return USES.getOrDefault(id, Set.of());
    }

    static List<SlimefunRecipes.GridRecipe> recipesFor(String id) {
        var recipes = RECIPES.getOrDefault(id, List.of());
        if (recipes.isEmpty() && id.startsWith("AV_")) {
            return RECIPES.getOrDefault(id.substring(3), List.of()).stream()
                    .filter(recipe -> "AV_DIVINE_ALTAR".equals(recipe.type())).toList();
        }
        return recipes;
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('_', ' ').strip();
    }

    /** Exact matches precede prefixes, then substrings. Preserve catalog order within each rank. */
    static List<String> search(String query) {
        String term = normalize(query);
        boolean shelf = term.startsWith("#");
        if (shelf) term = term.substring(1).strip();
        List<String> exact = new ArrayList<>();
        List<String> prefixes = new ArrayList<>();
        List<String> matches = new ArrayList<>();
        for (Entry item : SEARCH) {
            if (shelf) {
                if (item.keywords().contains(term)) matches.add(item.id());
            } else if (item.code().equals(term) || item.label().equals(term)) {
                exact.add(item.id());
            } else if (item.label().startsWith(term) || item.code().startsWith(term)) {
                prefixes.add(item.id());
            } else if (item.label().contains(term) || item.code().contains(term)) {
                matches.add(item.id());
            }
        }
        exact.addAll(prefixes);
        exact.addAll(matches);
        return exact;
    }
}
