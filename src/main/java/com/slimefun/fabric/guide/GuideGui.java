package com.slimefun.fabric.guide;

import com.google.gson.JsonObject;
import com.slimefun.fabric.ComputerGui;
import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SignInput;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunMod;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.Machines;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/** The Horizons Field Guide uses read-only vanilla containers throughout. */
public final class GuideGui {

    private static final int[] GRID_SLOTS = {3, 4, 5, 12, 13, 14, 21, 22, 23};
    private static final int DISPLAY_PAGE_SIZE = 9;
    private static final String[] LAYERS = {"Top Layer (Y+2)", "Middle Layer (Y+1)", "Bottom Layer (Y+0)"};
    private static final String[] COLUMNS = {"Left", "Center", "Right"};

    /** Slots inside the glass border (rows 1-4 x cols 1-7) for paged lists. */
    private static final int[] INNER_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43};

    /** J7 chapter pages: 21 cards (rows 1-3) + the painted age ribbon on row 4.
     *  Paged result listings keep the denser INNER_SLOTS above. */
    private static final int[] CARD_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34};

    private sealed interface GuideEntry {}
    private record Main() implements GuideEntry {}
    private record Chapter(String id) implements GuideEntry {}
    private record Journey(GuideIndex.Age age) implements GuideEntry {}
    private record JourneyIndex() implements GuideEntry {}
    private enum Listing { SHELF, SEARCH, USES, SOURCES }
    private record Results(Listing listing, String key, int page) implements GuideEntry {
        Results at(int newPage) {
            return new Results(listing, key, newPage);
        }
    }
    private record Recipe(String itemId, int index, int displayPage) implements GuideEntry {
        Recipe(String itemId, int index) {
            this(itemId, index, 0);
        }
    }

    private record DisplayRecipe(List<Ingredient> inputs, List<Ingredient> outputs, int chance) {}

    private static final Map<UUID, Deque<GuideEntry>> NORMAL_HISTORY = new HashMap<>();
    private static final Map<UUID, Deque<GuideEntry>> CHEAT_HISTORY = new HashMap<>();

    public static void open(ServerPlayer player) {
        render(player, false, history(player, false).getLast());
    }

    /** SF4 CheatSheetSlimefunGuide: all groups visible, click gives the item. */
    public static void openCheat(ServerPlayer player) {
        render(player, true, history(player, true).getLast());
    }

    private static Deque<GuideEntry> history(ServerPlayer player, boolean cheat) {
        return (cheat ? CHEAT_HISTORY : NORMAL_HISTORY).computeIfAbsent(player.getUUID(), id -> {
            Deque<GuideEntry> entries = new ArrayDeque<>();
            entries.addLast(new Main());
            return entries;
        });
    }

    public static void disconnect(ServerPlayer player) {
        NORMAL_HISTORY.remove(player.getUUID());
        CHEAT_HISTORY.remove(player.getUUID());
    }

    private static void visit(ServerPlayer player, boolean cheat, GuideEntry entry) {
        var entries = history(player, cheat);
        // Keep home at the bottom even when cycling between related recipes.
        if (entries.size() >= 64) {
            entries.removeFirst();
            entries.removeFirst();
            entries.addFirst(new Main());
        }
        entries.addLast(entry);
        render(player, cheat, entry);
    }

    private static void replace(ServerPlayer player, boolean cheat, GuideEntry entry) {
        Deque<GuideEntry> entries = history(player, cheat);
        entries.removeLast();
        entries.addLast(entry);
        render(player, cheat, entry);
    }

    private static void goBack(ServerPlayer player, boolean cheat) {
        Deque<GuideEntry> entries = history(player, cheat);
        if (entries.size() > 1) {
            entries.removeLast();
        }
        render(player, cheat, entries.getLast());
    }

    private static void goHome(ServerPlayer player, boolean cheat) {
        (cheat ? CHEAT_HISTORY : NORMAL_HISTORY).remove(player.getUUID());
        render(player, cheat, history(player, cheat).getLast());
    }

    private static void render(ServerPlayer player, boolean cheat, GuideEntry entry) {
        switch (entry) {
            case Main home -> openMain(player, cheat);
            case Chapter chapter -> openChapter(player, cheat, GuideIndex.chapter(chapter.id()));
            case Journey journey -> openJourney(player, cheat, journey.age());
            case JourneyIndex index -> openJourneyIndex(player, cheat);
            case Results results -> openResults(player, cheat, results);
            case Recipe recipe -> openRecipe(player, recipe, cheat);
        }
    }

    private static void addBackAndHome(ServerPlayer player, SimpleContainer c,
            Map<Integer, Runnable> actions, boolean cheat) {
        c.getItems().set(45, navItem(Items.ARROW, "Back"));
        actions.put(45, () -> goBack(player, cheat));
        c.getItems().set(48, navItem(Items.ENDER_EYE, "Guide home"));
        actions.put(48, () -> goHome(player, cheat));
    }

    private static void addSearch(ServerPlayer player, boolean cheat, SimpleContainer c,
            Map<Integer, Runnable> actions) {
        c.setItem(49, card(Items.COMPASS, "Search the guide", "Name, item ID or #shelf",
                "Try gold, steel plate or #alloys"));
        actions.put(49, () -> {
            player.closeContainer();
            SignInput.open(player, "Search Horizons", query -> openSearch(player, query, 0, cheat));
        });
    }

    private static void openMain(ServerPlayer player, boolean cheat) {
        var c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        var storage = SlimefunStorage.get(player.level().getServer());
        var learned = storage.unlocked(player.getUUID());
        int index = 0;
        for (var chapter : GuideIndex.chapters()) {
            int slot = INNER_SLOTS[index++];
            c.setItem(slot, card(chapter.icon(), chapter.title(), chapter.shelves().size() + " sections", chapter.hint()));
            actions.put(slot, () -> visit(player, cheat, new Chapter(chapter.id())));
        }

        // the journey gets a dedicated page so the home rail stays fixed no
        // matter how many ages the pack grows: one badge summarizing progress,
        // then the pinned designs row, which is promised as seven slots.
        int totalTopics = 0;
        int doneTopics = 0;
        for (var age : GuideIndex.AGES) {
            var topics = age.projects().stream().map(project -> Researches.ofItem(project.id()))
                    .filter(java.util.Objects::nonNull).distinct().toList();
            totalTopics += topics.size();
            doneTopics += (int) topics.stream().filter(topic -> learned.contains(topic.key())).count();
        }
        int journeySlot = 28 + Math.max(0, index - 14);
        var journeyBadge = card(Items.RECOVERY_COMPASS, "The Journey",
                doneTopics + " / " + totalTopics + " studies across " + GuideIndex.AGES.size() + " ages",
                "Follow the milestones from first fire to infinity.");
        if (doneTopics == totalTopics) journeyBadge.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        c.setItem(journeySlot, journeyBadge);
        actions.put(journeySlot, () -> visit(player, cheat, new JourneyIndex()));

        int next = 37;
        for (String id : storage.guidePins(player.getUUID())) {
            if (!visible(player, cheat, id)) continue;
            c.setItem(next, preview(id, learned, cheat));
            actions.put(next++, () -> visit(player, cheat, new Recipe(id, 0)));
        }
        if (next == 37) {
            c.setItem(37, card(Items.NAME_TAG, "Pinned designs", "Keep seven designs here",
                    "Select the name tag on a recipe to pin it."));
        }
        c.setItem(48, card(Items.BOOK, "Field journal", learned.size() + " / " + Researches.all().size()
                + " studies", "Follow the milestones above or pick a discipline."));
        addSearch(player, cheat, c, actions);
        open(player, c, actions, ComputerGui.windowTitle(cheat ? "Operator index" : "Slimetech New Horizons", "atlas"));
    }

    private static void openChapter(ServerPlayer player, boolean cheat, GuideIndex.Chapter chapter) {
        var c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        int index = 0;
        for (String shelf : chapter.shelves()) {
            var items = GuideIndex.items(shelf);
            String first = items.stream().filter(id -> visible(player, cheat, id)).findFirst().orElse(null);
            if (first == null) continue;
            int slot = CARD_SLOTS[index++];
            var item = SlimefunItems.stack(first);
            item.set(DataComponents.CUSTOM_NAME, guideLore(shelf, ChatFormatting.AQUA));
            item.set(DataComponents.LORE, new ItemLore(List.of(
                    guideLore(items.size() + " designs", ChatFormatting.GOLD),
                    guideLore("Search with #" + shelf, ChatFormatting.GRAY))));
            c.setItem(slot, item);
            actions.put(slot, () -> visit(player, cheat, new Results(Listing.SHELF, shelf, 0)));
        }
        addBackAndHome(player, c, actions, cheat);
        addSearch(player, cheat, c, actions);
        open(player, c, actions, chapterTitle(chapter));
    }

    /** J7: chapter pages open in the layered frame — tier 2 chrome with the
     *  chapter's discipline accent strip. Falls back to neutral chrome when
     *  the chapter is unmapped. */
    private static Component chapterTitle(GuideIndex.Chapter chapter) {
        String discipline = com.slimefun.fabric.horizons.Visuals.chapterDiscipline(chapter.id());
        return ComputerGui.windowTitle(chapter.title(), "guide", 6, 2, discipline, chapter.id());
    }

    /** All ages of the journey with per-age progress — the home screen links here
     *  so the rail never constrains how many ages the pack can grow. */
    private static void openJourneyIndex(ServerPlayer player, boolean cheat) {
        var c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        var learned = SlimefunStorage.get(player.level().getServer()).unlocked(player.getUUID());
        int index = 0;
        for (var age : GuideIndex.AGES) {
            var topics = age.projects().stream().map(project -> Researches.ofItem(project.id()))
                    .filter(java.util.Objects::nonNull).distinct().toList();
            long done = topics.stream().filter(topic -> learned.contains(topic.key())).count();
            var badge = card(age.icon(), age.name(), done + " / " + topics.size() + " studies", age.hint());
            if (done == topics.size()) badge.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            int slot = INNER_SLOTS[index++];
            c.setItem(slot, badge);
            actions.put(slot, () -> visit(player, cheat, new Journey(age)));
        }
        addBackAndHome(player, c, actions, cheat);
        addSearch(player, cheat, c, actions);
        open(player, c, actions, title("The Journey"));
    }

    private static void openJourney(ServerPlayer player, boolean cheat, GuideIndex.Age age) {
        var c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        var learned = SlimefunStorage.get(player.level().getServer()).unlocked(player.getUUID());
        int index = 0;
        for (var project : age.projects()) {
            String id = project.id();
            if (!visible(player, cheat, id)) continue;
            int slot = INNER_SLOTS[index++];
            var stack = preview(id, learned, cheat);
            var research = Researches.ofItem(id);
            if (research != null && learned.contains(research.key())) {
                stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                appendDetailLore(stack, List.of(guideLore("Studied", ChatFormatting.GREEN)));
            }
            appendDetailLore(stack, List.of(guideLore(project.hint(), ChatFormatting.GOLD)));
            c.setItem(slot, stack);
            actions.put(slot, () -> visit(player, cheat, new Recipe(id, 0)));
        }
        addBackAndHome(player, c, actions, cheat);
        addSearch(player, cheat, c, actions);
        open(player, c, actions, title(age.name()));
    }

    private static ItemStack card(net.minecraft.world.item.Item item, String name, String status, String hint) {
        var stack = namedVanilla(item, name);
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                guideLore(status, ChatFormatting.AQUA), guideLore(hint, ChatFormatting.GRAY))));
        return stack;
    }

    private static Component title(String text) {
        return ComputerGui.windowTitle(text, "guide");
    }

    public static void openSearch(ServerPlayer player, String query, int page, boolean cheat) {
        visit(player, cheat, new Results(Listing.SEARCH, query, page));
    }

    private static boolean visible(ServerPlayer player, boolean cheat, String id) {
        if (cheat) {
            return true;
        }
        var data = SlimefunData.items.getAsJsonObject(id);
        boolean guideHidden = data != null && data.has("guideHidden")
                && data.get("guideHidden").getAsBoolean();
        return !guideHidden && !SlimefunItems.disabledFor(player.level().getServer(), id);
    }

    private static ItemStack preview(String id, Set<String> learned, boolean cheat) {
        ItemStack stack = SlimefunItems.stack(id);
        var research = Researches.ofItem(id);
        if (!cheat && research != null && !learned.contains(research.key())) {
            appendDetailLore(stack, List.of(
                    guideLore(research.name() + " • " + research.cost() + " levels", ChatFormatting.GOLD),
                    guideLore("Preview before researching", ChatFormatting.GRAY)));
        }
        return stack;
    }

    private static void openResults(ServerPlayer player, boolean cheat, Results results) {
        String key = results.key();
        Collection<String> ids = switch (results.listing()) {
            case SHELF -> GuideIndex.items(key);
            case SEARCH -> GuideIndex.search(key);
            case USES -> GuideIndex.uses(key);
            case SOURCES -> GuideIndex.sources(key);
        };
        String label = switch (results.listing()) {
            case SHELF -> key;
            case SEARCH -> "Search • " + key;
            case USES -> "Used in";
            case SOURCES -> "Produced by";
        };
        var matches = ids.stream().filter(id -> visible(player, cheat, id)).toList();
        var c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        int pages = Math.max(1, Math.ceilDiv(matches.size(), INNER_SLOTS.length));
        int page = Math.clamp(results.page(), 0, pages - 1);
        int start = page * INNER_SLOTS.length;
        var learned = SlimefunStorage.get(player.level().getServer()).unlocked(player.getUUID());
        for (int i = start; i < Math.min(start + INNER_SLOTS.length, matches.size()); i++) {
            int slot = INNER_SLOTS[i - start];
            String id = matches.get(i);
            c.setItem(slot, preview(id, learned, cheat));
            actions.put(slot, cheat ? () -> giveItem(player, id) : () -> visit(player, false, new Recipe(id, 0)));
        }
        if (matches.isEmpty()) c.setItem(22, navItem(Items.SPYGLASS, "No matches • search again below"));
        addBackAndHome(player, c, actions, cheat);
        addSearch(player, cheat, c, actions);
        c.setItem(50, navItem(Items.BOOK, matches.size() + " results • " + (page + 1) + " / " + pages));
        if (page + 1 < pages) {
            c.setItem(53, navItem(Items.PAPER, "Next page"));
            actions.put(53, () -> replace(player, cheat, results.at(page + 1)));
        }
        if (page > 0) {
            c.setItem(46, navItem(Items.PAPER, "Previous page"));
            actions.put(46, () -> replace(player, cheat, results.at(page - 1)));
        }
        if (label.length() > 24) label = label.substring(0, 23) + "…";
        open(player, c, actions, title(label));
    }

    private static void openRecipe(ServerPlayer player, Recipe entry, boolean cheat) {
        String itemId = entry.itemId();
        SimpleContainer c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        var assembly = GuideIndex.assembly(itemId);
        int back = assembly == null ? 0 : 51;
        c.setItem(back, navItem(Items.ARROW, "Back"));
        actions.put(back, () -> goBack(player, cheat));
        c.setItem(8, navItem(Items.ENDER_EYE, "Guide home"));
        actions.put(8, () -> goHome(player, cheat));
        c.setItem(16, SlimefunItems.stack(itemId));

        List<SlimefunRecipes.GridRecipe> recipes = recipesFor(itemId);
        String title;
        if (assembly != null) {
            showAssembly(player, cheat, itemId, c, actions, assembly);
            title = "Assembly • 6 × 6";
        } else if (recipes.isEmpty()) {
            JsonObject structure = multiblockStructure(itemId);
            if (structure != null) {
                showMultiblock(c, structure);
                title = "Multiblock Structure";
            } else {
                if (GuideIndex.sources(itemId).isEmpty()) {
                    c.setItem(10, namedVanilla(Items.BARRIER, "Obtained through gameplay"));
                }
                title = "Item";
            }
        } else {
            int recipeIdx = Math.min(entry.index(), recipes.size() - 1);
            SlimefunRecipes.GridRecipe recipe = recipes.get(recipeIdx);
            c.setItem(16, SlimefunItems.stack(itemId, recipe.out().count()));
            for (int i = 0; i < GRID_SLOTS.length; i++) {
                Ingredient ing = recipe.grid()[i];
                if (ing != null) {
                    ItemStack input = ing.stack();
                    if (ing.count() > input.getMaxStackSize()) {
                        input.setCount(input.getMaxStackSize());
                        appendDetailLore(input, List.of(guideLore(
                                "Required input: " + ing.count() + "× ", ChatFormatting.GRAY)
                                .append(ing.display())));
                    }
                    addDetailStack(player, cheat, itemId, c, actions, GRID_SLOTS[i], input);
                }
            }
            String type = recipe.type();
            String stationId = recipeStationId(type);
            addDetailStack(player, cheat, itemId, c, actions, 10, stationId != null
                    ? SlimefunItems.stack(stationId) : namedVanilla(Items.CRAFTING_TABLE, type));
            if (recipes.size() > 1) {
                c.setItem(31, navItem(Items.BOOK, "Recipe " + (recipeIdx + 1) + "/" + recipes.size()));
                if (recipeIdx > 0) {
                    c.setItem(30, navItem(Items.PAPER, "Previous recipe"));
                    actions.put(30, () -> replace(player, cheat, new Recipe(itemId, recipeIdx - 1, entry.displayPage())));
                }
                if (recipeIdx + 1 < recipes.size()) {
                    c.setItem(32, navItem(Items.PAPER, "Next recipe"));
                    actions.put(32, () -> replace(player, cheat, new Recipe(itemId, recipeIdx + 1, entry.displayPage())));
                }
            }
            title = "Recipe";
        }

        JsonObject megastructureInfo = HorizonsGuide.structureForController(itemId);
        if (megastructureInfo != null) {
            appendMegastructureLore(c.getItem(16), megastructureInfo);
        }
        var storage = SlimefunStorage.get(player.level().getServer());
        boolean pinned = storage.guidePins(player.getUUID()).contains(itemId);
        c.setItem(6, navItem(Items.NAME_TAG, pinned ? "Unpin design" : "Pin to guide home"));
        actions.put(6, () -> {
            if (!storage.toggleGuidePin(player.getUUID(), itemId)) {
                player.sendSystemMessage(Component.literal("Unpin a design first. Your guide holds seven."));
            }
            openRecipe(player, entry, cheat);
        });
        if (!GuideIndex.uses(itemId).isEmpty()) {
            c.setItem(7, navItem(Items.SPYGLASS, "Used in • " + GuideIndex.uses(itemId).size()));
            actions.put(7, () -> visit(player, cheat, new Results(Listing.USES, itemId, 0)));
        }
        if (!GuideIndex.sources(itemId).isEmpty()) {
            c.setItem(15, navItem(Items.PISTON, "Produced by • " + GuideIndex.sources(itemId).size()));
            actions.put(15, () -> visit(player, cheat, new Results(Listing.SOURCES, itemId, 0)));
        }
        var research = Researches.ofItem(itemId);
        if (!cheat && research != null && !Researches.isUnlocked(player, research)) {
            c.setItem(25, card(Items.EXPERIENCE_BOTTLE, "Study " + research.name(),
                    research.cost() + " XP levels", "Click to begin research"));
            actions.put(25, () -> {
                if (Researches.tryUnlock(player, research)) openRecipe(player, entry, false);
            });
        }
        if (assembly == null) showDisplayRecipes(player, cheat, entry, c, actions);
        if (megastructureInfo != null && entry.displayPage() == 0) {
            showMegastructureLayers(c, megastructureInfo);
        }
        open(player, c, actions, ComputerGui.windowTitle(title, assembly == null ? "blueprint" : "assembly"));
    }

    private static void showAssembly(ServerPlayer player, boolean cheat, String itemId,
            SimpleContainer c, Map<Integer, Runnable> actions, GuideIndex.Assembly assembly) {
        for (int i = 0; i < assembly.cells().size(); i++) {
            String input = assembly.cells().get(i);
            if (input.isEmpty()) continue;
            ItemStack stack = input.startsWith("minecraft:")
                    ? new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM
                            .getValue(net.minecraft.resources.Identifier.parse(input)))
                    : SlimefunItems.stack(input);
            addDetailStack(player, cheat, itemId, c, actions, i + i / 6 * 3, stack);
        }
        addDetailStack(player, cheat, itemId, c, actions, 34, SlimefunItems.stack(assembly.station()));
        c.setItem(43, card(Items.REDSTONE_TORCH, "Charge the station", "10,000,000 J per craft",
                "Match the six rows on the left. Leave gaps empty."));
    }

    private static void addDetailStack(ServerPlayer player, boolean cheat, String itemId,
            SimpleContainer c, Map<Integer, Runnable> actions, int slot, ItemStack stack) {
        c.setItem(slot, stack);
        String linkedId = SlimefunItems.idOf(stack);
        if (linkedId != null && SlimefunItems.get(linkedId) != null && !linkedId.equals(itemId)
                && visible(player, cheat, linkedId)) {
            actions.put(slot, () -> visit(player, cheat, new Recipe(linkedId, 0)));
        }
    }

    private static void showDisplayRecipes(ServerPlayer player, boolean cheat, Recipe entry,
            SimpleContainer c, Map<Integer, Runnable> actions) {
        String itemId = entry.itemId();
        Machines.MachineDef machine = Machines.get(multiblockName(itemId));
        String recipeType = machine != null ? machine.recipeType() : itemId;
        List<Electric.Fuel> fuels = Electric.fuelsFor(itemId);
        Set<DisplayRecipe> recipes = new LinkedHashSet<>();
        Set<DisplayRecipe> electricBaseRecipes = new LinkedHashSet<>();
        for (Electric.MRecipe recipe : Electric.recipesFor(itemId)) {
            recipes.add(new DisplayRecipe(recipe.in(), recipe.out(), recipe.chance()));
            if (!recipe.out().isEmpty()) {
                electricBaseRecipes.add(new DisplayRecipe(recipe.in(), List.of(recipe.out().getFirst()), 100));
            }
        }
        for (SlimefunRecipes.SingleRecipe recipe : SlimefunRecipes.singleRecipes(recipeType)) {
            DisplayRecipe pair = new DisplayRecipe(List.of(recipe.in()), List.of(recipe.out()), 100);
            if (!electricBaseRecipes.contains(pair)) {
                recipes.add(pair);
            }
        }
        JsonObject megastructure = HorizonsGuide.structureForController(itemId);
        if (megastructure != null && megastructure.has("recipes")) {
            for (var element : megastructure.getAsJsonArray("recipes")) {
                var recipe = element.getAsJsonObject();
                List<Ingredient> inputs = List.of(HorizonsGuide.ingredient(
                        recipe.get("in").getAsString(), recipe.get("cost").getAsInt()));
                List<Ingredient> outputs = List.of(HorizonsGuide.ingredient(
                        recipe.get("out").getAsString(), 1));
                recipes.add(new DisplayRecipe(inputs, outputs, 100));
            }
        }
        List<SlimefunRecipes.GridRecipe> gridRecipes = machine != null
                ? SlimefunRecipes.gridRecipes(recipeType) : GuideIndex.byStation(recipeType);
        for (SlimefunRecipes.GridRecipe recipe : gridRecipes) {
            if (!recipeType.equals(recipe.type())) {
                continue;
            }
            List<Ingredient> inputs = new ArrayList<>();
            for (Ingredient ingredient : recipe.grid()) {
                if (ingredient != null) {
                    inputs.add(ingredient);
                }
            }
            if (!inputs.isEmpty() || fuels.isEmpty()) {
                DisplayRecipe pair = new DisplayRecipe(inputs, List.of(recipe.out()), 100);
                if (!electricBaseRecipes.contains(pair)) {
                    recipes.add(pair);
                }
            }
        }

        int total = recipes.size() + fuels.size();
        if (total == 0) {
            return;
        }
        int pages = (total + DISPLAY_PAGE_SIZE - 1) / DISPLAY_PAGE_SIZE;
        int page = Math.min(entry.displayPage(), pages - 1);
        String pageLabel = " (" + (page + 1) + " / " + pages + ")";
        if (page > 0) {
            c.setItem(28, navItem(Items.PAPER, "Previous page" + pageLabel));
            actions.put(28, () -> replace(player, cheat, new Recipe(itemId, entry.index(), page - 1)));
        }
        if (page + 1 < pages) {
            c.setItem(34, navItem(Items.PAPER, "Next page" + pageLabel));
            actions.put(34, () -> replace(player, cheat, new Recipe(itemId, entry.index(), page + 1)));
        }

        List<DisplayRecipe> pairs = new ArrayList<>(recipes);
        int start = page * DISPLAY_PAGE_SIZE;
        for (int col = 0; col < DISPLAY_PAGE_SIZE && start + col < total; col++) {
            int index = start + col;
            ItemStack input;
            ItemStack output;
            if (index < pairs.size()) {
                DisplayRecipe pair = pairs.get(index);
                input = displayStack(pair.inputs(), "Required inputs", 100);
                output = displayStack(pair.outputs(), "Outputs", pair.chance());
            } else {
                Electric.Fuel fuel = fuels.get(index - pairs.size());
                input = fuel.item() != null ? fuel.item().stack()
                        : namedVanilla(Items.PAPER, "Fuel tag: #" + fuel.tag().location());
                output = fuel.byproduct() != null ? fuel.byproduct().stack()
                        : namedVanilla(Items.REDSTONE, "Generates energy");
                appendDetailLore(output, List.of(guideLore("Fuel duration: " + fuel.seconds() + "s", ChatFormatting.GRAY)));
            }
            addDetailStack(player, cheat, itemId, c, actions, 36 + col, input);
            addDetailStack(player, cheat, itemId, c, actions, 45 + col, output);
        }
    }

    private static ItemStack displayStack(List<Ingredient> ingredients, String label, int chance) {
        if (ingredients.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = ingredients.getFirst().stack();
        List<Component> details = new ArrayList<>();
        if (ingredients.size() > 1) {
            details.add(guideLore(label + ":", ChatFormatting.GRAY));
            for (Ingredient ingredient : ingredients) {
                details.add(guideLore(ingredient.count() + "× ", ChatFormatting.GRAY).append(ingredient.display()));
            }
        } else if (ingredients.getFirst().count() > stack.getMaxStackSize()) {
            Ingredient ingredient = ingredients.getFirst();
            details.add(guideLore(label + ": " + ingredient.count() + "× ", ChatFormatting.GRAY)
                    .append(ingredient.display()));
        }
        if (chance < 100) {
            details.add(guideLore("Success chance: " + chance + "%", ChatFormatting.GRAY));
        }
        if (!details.isEmpty()) {
            appendDetailLore(stack, details);
        }
        return stack;
    }

    private static void appendMegastructureLore(ItemStack stack, JsonObject structure) {
        List<Component> details = new ArrayList<>();
        int layers = structure.getAsJsonArray("layers").size();
        int rows = structure.getAsJsonArray("layers").get(0).getAsJsonArray().size();
        int cols = structure.getAsJsonArray("layers").get(0).getAsJsonArray().get(0).getAsString().length();
        details.add(guideLore("Megastructure: " + structure.get("name").getAsString(), ChatFormatting.AQUA));
        details.add(guideLore(layers + " layers • " + cols + "×" + rows + " footprint", ChatFormatting.GRAY));
        if (structure.has("attunement")) {
            List<String> attunement = new ArrayList<>();
            for (var element : structure.getAsJsonArray("attunement")) {
                attunement.add(displayName(element.getAsString()));
            }
            if (!attunement.isEmpty()) {
                details.add(guideLore("Attunement offerings:", ChatFormatting.GOLD));
                for (String required : attunement) {
                    details.add(guideLore("• " + required, ChatFormatting.GOLD));
                }
            }
            if (structure.has("consumeAttunement") && structure.get("consumeAttunement").getAsBoolean()) {
                details.add(guideLore("The attunement offering is consumed", ChatFormatting.RED));
            }
        }
        details.add(guideLore("Parallel recipes: 1 per " + structure.get("parallelPerCasing").getAsInt()
                + " casing blocks, max " + structure.get("maxParallels").getAsInt(), ChatFormatting.GRAY));
        if (structure.has("dimension")) {
            details.add(guideLore("Must form in " + structure.get("dimension").getAsString(), ChatFormatting.LIGHT_PURPLE));
        }
        if (structure.has("maxY")) {
            details.add(guideLore("Must form at or below Y " + structure.get("maxY").getAsInt(), ChatFormatting.LIGHT_PURPLE));
        }
        if (structure.has("minRadius")) {
            details.add(guideLore("Must be at least " + structure.get("minRadius").getAsInt()
                    + " blocks from the dimension center", ChatFormatting.LIGHT_PURPLE));
        }
        if (structure.has("voidAnchor") && structure.get("voidAnchor").getAsBoolean()) {
            details.add(guideLore("Anchored over the void; falling matter feeds its throat", ChatFormatting.LIGHT_PURPLE));
        }
        if (structure.has("resonanceEntity")) {
            details.add(guideLore("Requires " + structure.get("resonanceCount").getAsInt() + "× "
                    + structure.get("resonanceEntity").getAsString() + " within "
                    + structure.get("resonanceRange").getAsInt() + " blocks", ChatFormatting.LIGHT_PURPLE));
        }
        details.add(guideLore("Layer patterns appear below; use the placed controller's ghost preview while building.", ChatFormatting.DARK_GRAY));
        appendDetailLore(stack, details);
    }

    private static void showMegastructureLayers(SimpleContainer c, JsonObject structure) {
        var layers = structure.getAsJsonArray("layers");
        int shown = Math.min(5, layers.size());
        for (int layerIndex = 0; layerIndex < shown; layerIndex++) {
            boolean aggregate = layers.size() > 5 && layerIndex == 4;
            ItemStack icon = layerIcon(structure, layerIndex);
            List<Component> lore = new ArrayList<>();
            if (aggregate) {
                icon.set(DataComponents.CUSTOM_NAME, guideLore(
                        "Layers 5–" + layers.size() + " of " + layers.size(), ChatFormatting.AQUA));
                for (int extra = 4; extra < layers.size(); extra++) {
                    addLayerLore(lore, structure, extra, layers.size());
                }
            } else {
                icon.set(DataComponents.CUSTOM_NAME, guideLore(
                        "Layer " + (layerIndex + 1) + " of " + layers.size(), ChatFormatting.AQUA));
                addLayerLore(lore, structure, layerIndex, layers.size());
            }
            icon.set(DataComponents.LORE, new ItemLore(lore));
            c.setItem(29 + layerIndex, icon);
        }
    }

    private static void addLayerLore(List<Component> lore, JsonObject structure, int layerIndex, int total) {
        var rows = structure.getAsJsonArray("layers").get(layerIndex).getAsJsonArray();
        var legend = structure.getAsJsonObject("legend");
        lore.add(guideLore("Layer " + (layerIndex + 1) + "/" + total + " • bottom-up", ChatFormatting.GRAY));
        java.util.Map<Character, Integer> counts = new java.util.HashMap<>();
        for (var row : rows) {
            String pattern = row.getAsString();
            lore.add(guideLore(pattern, ChatFormatting.DARK_GRAY));
            for (int i = 0; i < pattern.length(); i++) {
                counts.merge(pattern.charAt(i), 1, Integer::sum);
            }
        }
        List<String> materials = new ArrayList<>();
        counts.entrySet().stream()
                .filter(entry -> entry.getKey() != '.' && entry.getKey() != '~' && entry.getKey() != 'X')
                .sorted(java.util.Map.Entry.<Character, Integer>comparingByValue().reversed())
                .limit(4)
                .forEach(entry -> {
                    String symbol = String.valueOf(entry.getKey());
                    JsonObject cell = legend.has(symbol) ? legend.getAsJsonObject(symbol) : null;
                    if (cell != null && cell.has("sf")) {
                        materials.add(entry.getValue() + "× " + displayName(cell.get("sf").getAsString())
                                + (cell.has("optional") && cell.get("optional").getAsBoolean() ? " (optional)" : ""));
                    } else if (cell != null && cell.has("block")) {
                        materials.add(entry.getValue() + "× " + cell.get("block").getAsString());
                    }
                });
        for (String material : materials) {
            lore.add(guideLore(material, ChatFormatting.GOLD));
        }
        lore.add(guideLore(". air • ~ any • X controller", ChatFormatting.DARK_GRAY));
    }

    private static ItemStack layerIcon(JsonObject structure, int layerIndex) {
        var rows = structure.getAsJsonArray("layers").get(layerIndex).getAsJsonArray();
        var legend = structure.getAsJsonObject("legend");
        java.util.Map<Character, Integer> counts = new java.util.HashMap<>();
        for (var row : rows) {
            for (char symbol : row.getAsString().toCharArray()) {
                counts.merge(symbol, 1, Integer::sum);
            }
        }
        char dominant = counts.entrySet().stream()
                .filter(entry -> entry.getKey() != '.' && entry.getKey() != '~' && entry.getKey() != 'X')
                .max(java.util.Map.Entry.comparingByValue())
                .map(java.util.Map.Entry::getKey).orElse('~');
        JsonObject cell = legend.has(String.valueOf(dominant))
                ? legend.getAsJsonObject(String.valueOf(dominant)) : null;
        if (cell != null && cell.has("sf")) {
            return SlimefunItems.stack(cell.get("sf").getAsString());
        }
        if (cell != null && cell.has("block")) {
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
                    net.minecraft.resources.Identifier.parse(cell.get("block").getAsString()));
            if (item != null && item != Items.AIR) {
                return new ItemStack(item);
            }
        }
        if (SlimefunItems.get(structure.get("casing").getAsString()) != null) {
            return SlimefunItems.stack(structure.get("casing").getAsString());
        }
        return new ItemStack(Items.STAINED_GLASS_PANE.lightGray());
    }

    private static String displayName(String id) {
        var item = SlimefunItems.get(id);
        if (item != null) {
            return item.name().getString();
        }
        if (id.indexOf(':') >= 0) {
            var vanilla = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
                    net.minecraft.resources.Identifier.parse(id));
            if (vanilla != null && vanilla != Items.AIR) {
                return new ItemStack(vanilla).getHoverName().getString();
            }
        }
        return id;
    }

    private static void appendDetailLore(ItemStack stack, List<Component> details) {
        List<Component> lore = new ArrayList<>(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lore.addAll(details);
        stack.set(DataComponents.LORE, new ItemLore(lore));
    }

    private static void showMultiblock(SimpleContainer c, JsonObject structure) {
        var grid = structure.getAsJsonArray("grid");
        int trigger = switch (structure.get("trigger").getAsString()) {
            case "UP" -> 7;
            case "DOWN" -> 1;
            default -> 4;
        };
        for (int row = 0; row < LAYERS.length; row++) {
            int slot = row * 9 + 2;
            c.getItems().set(slot, navItem(Items.PAPER, LAYERS[row]));
        }
        for (int i = 0; i < GRID_SLOTS.length; i++) {
            var cell = grid.get(i);
            ItemStack stack;
            if (cell.isJsonNull()) {
                stack = namedVanilla(Items.STAINED_GLASS_PANE.lightGray(), "Empty (Air)");
            } else {
                var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
                        net.minecraft.resources.Identifier.withDefaultNamespace(
                                cell.getAsString().toLowerCase(java.util.Locale.ROOT)));
                stack = new ItemStack(item);
            }
            List<Component> lore = new ArrayList<>();
            lore.add(guideLore(LAYERS[i / 3] + " • " + COLUMNS[i % 3], ChatFormatting.GRAY));
            if (stack.is(Items.FLINT_AND_STEEL)) {
                lore.add(guideLore("Light a fire here with Flint and Steel", ChatFormatting.GRAY));
            }
            if (i == trigger) {
                stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                lore.add(guideLore("Right-click this block to use", ChatFormatting.AQUA));
            }
            stack.set(DataComponents.LORE, new ItemLore(lore));
            c.getItems().set(GRID_SLOTS[i], stack);
        }
        ItemStack instructions = namedVanilla(Items.OAK_FENCE, "Multiblock Structure (Front View)");
        instructions.set(DataComponents.LORE, new ItemLore(List.of(
                guideLore("Build the 3×3 structure as shown.", ChatFormatting.GRAY),
                guideLore("Empty slots do not require a block.", ChatFormatting.GRAY),
                guideLore("Right-click the highlighted ", ChatFormatting.AQUA)
                        .append(c.getItem(GRID_SLOTS[trigger]).getHoverName()).append("."))));
        c.getItems().set(10, instructions);
    }

    private static MutableComponent guideLore(String text, ChatFormatting color) {
        return Component.literal(text).setStyle(Style.EMPTY.withColor(color).withItalic(false));
    }

    // ---------------- helpers ----------------

    private static void giveItem(ServerPlayer player, String id) {
        ItemStack stack = SlimefunItems.stack(id);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    private static void open(ServerPlayer player, SimpleContainer c, Map<Integer, Runnable> actions,
            Component title) {
        try {
            player.openMenu(new SimpleMenuProvider(
                    (syncId, inventory, p) -> new GuideMenu(syncId, inventory, c, actions), title));
        } catch (Exception e) {
            SlimefunMod.LOGGER.error("Failed to open guide menu for {}", player.getName().getString(), e);
            player.sendSystemMessage(Component.literal("Failed to open the guide — check server log"));
        }
    }

    public static List<SlimefunRecipes.GridRecipe> recipesFor(String itemId) {
        return GuideIndex.recipesFor(itemId);
    }

    /** machines.json multiblock structure for an item id (ENHANCED_CRAFTING_TABLE
     * -> EnhancedCraftingTable), or null when the item is not a multiblock. */
    private static JsonObject multiblockStructure(String itemId) {
        com.google.gson.JsonElement e = SlimefunData.machines.get(multiblockName(itemId));
        return e != null && e.isJsonObject() && e.getAsJsonObject().has("grid")
                ? e.getAsJsonObject() : null;
    }

    // machine guide items whose multiblock def key does not derive from the item id
    private static final java.util.Map<String, String> MULTIBLOCK_DEF_NAMES = java.util.Map.of(
            "SUPREME_MULTIBLOCK_CORE", "MultiBlockCoreFabricator",
            "SUPREME_MULTIBLOCK_MAGICAL", "MultiBlockMagicalFabricator",
            "SUPREME_MULTIBLOCK_GEAR", "MultiBlockGearFabricator");

    private static String multiblockName(String itemId) {
        String aliased = MULTIBLOCK_DEF_NAMES.get(itemId);
        if (aliased != null) {
            return aliased;
        }
        StringBuilder sb = new StringBuilder();
        for (String part : itemId.split("_")) {
            if (part.isEmpty()) {
                continue;
            }
            sb.append(Character.toUpperCase(part.charAt(0)))
                    .append(part.substring(1).toLowerCase(java.util.Locale.ROOT));
        }
        return sb.toString();
    }

    // machine recipe types whose guide item id does not derive from the machine class name
    private static final java.util.Map<String, String> STATION_ITEM_IDS = java.util.Map.of(
            "SUPREME_CORE_FABRICATOR", "SUPREME_MULTIBLOCK_CORE",
            "SUPREME_MAGICAL_FABRICATOR", "SUPREME_MULTIBLOCK_MAGICAL",
            "SUPREME_GEAR_FABRICATOR", "SUPREME_MULTIBLOCK_GEAR");

    private static String recipeStationId(String type) {
        if (SlimefunItems.get(type) != null) {
            return type;
        }
        String aliased = STATION_ITEM_IDS.get(type);
        if (aliased != null && SlimefunItems.get(aliased) != null) {
            return aliased;
        }
        for (Machines.MachineDef machine : Machines.all()) {
            if (type.equals(machine.recipeType())) {
                String id = machine.name().replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                        .toUpperCase(java.util.Locale.ROOT);
                if (SlimefunItems.get(id) != null) {
                    return id;
                }
            }
        }
        return null;
    }

    private static ItemStack navItem(net.minecraft.world.item.Item item, String name) {
        ItemStack s = new ItemStack(item);
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(name)
                .setStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW).withItalic(false)));
        return s;
    }

    private static ItemStack namedVanilla(net.minecraft.world.item.Item item, String name) {
        ItemStack s = new ItemStack(item);
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal(name).setStyle(Style.EMPTY.withItalic(false)));
        return s;
    }
}
