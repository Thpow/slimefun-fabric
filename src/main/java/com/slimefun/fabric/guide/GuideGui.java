package com.slimefun.fabric.guide;

import com.google.gson.JsonObject;
import com.slimefun.fabric.Addons;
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

/** Builds and opens the Slimefun Guide chest screens. */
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

    private record GuideSection(String key, String title, ItemStack icon, List<String> groups) {}

    private sealed interface GuideEntry permits Main, GroupIndex, Armor, Category, Search, Recipe {}
    private record Main(int page) implements GuideEntry {}
    private record GroupIndex(String sectionKey, int page) implements GuideEntry {}
    private record Armor(int page) implements GuideEntry {}
    private record Category(String group, int page) implements GuideEntry {}
    private record Search(String query, int page) implements GuideEntry {}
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
            entries.addLast(new Main(0));
            return entries;
        });
    }

    private static void visit(ServerPlayer player, boolean cheat, GuideEntry entry) {
        history(player, cheat).addLast(entry);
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
            case Main(var page) -> openMain(player, page, cheat);
            case GroupIndex(var key, var page) -> guideSections(cheat).stream()
                    .filter(section -> section.key().equals(key)).findFirst()
                    .ifPresentOrElse(section -> openGroupIndex(player, section, page, cheat),
                            () -> goBack(player, cheat));
            case Armor(var page) -> openArmor(player, page, cheat);
            case Category(var group, var page) -> openCategory(player, group, page, cheat);
            case Search(var query, var page) -> renderSearch(player, query, page, cheat);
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

    // ---------------- pages ----------------

    private static void openMain(ServerPlayer player, int page, boolean cheat) {
        List<GuideSection> sections = guideSections(cheat);

        SimpleContainer c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        int start = Math.max(0, page) * INNER_SLOTS.length;
        for (int i = start; i < Math.min(start + INNER_SLOTS.length, sections.size()); i++) {
            int slot = INNER_SLOTS[i - start];
            GuideSection section = sections.get(i);
            c.getItems().set(slot, section.icon().copy());
            actions.put(slot, () -> visit(player, cheat,
                    section.key().equals("@armor") ? new Armor(0) : new GroupIndex(section.key(), 0)));
        }

        int totalPages = Math.max(1, (sections.size() + INNER_SLOTS.length - 1) / INNER_SLOTS.length);
        if (start + INNER_SLOTS.length < sections.size()) {
            c.getItems().set(53, navItem(Items.PAPER, "Next page"));
            actions.put(53, () -> replace(player, cheat, new Main(page + 1)));
        }
        if (page > 0) {
            c.getItems().set(46, navItem(Items.PAPER, "Previous page"));
            actions.put(46, () -> replace(player, cheat, new Main(page - 1)));
            c.getItems().set(45, navItem(Items.ENDER_EYE, "Guide home"));
            actions.put(45, () -> goHome(player, cheat));
        }
        if (totalPages > 1) {
            c.getItems().set(50, navItem(Items.CLOCK, "Page " + (page + 1) + " / " + totalPages));
        }

        c.getItems().set(49, navItem(Items.COMPASS, "Search the guide"));
        actions.put(49, () -> {
            player.closeContainer();
            SignInput.open(player, "Search Slimefun",
                    q -> openSearch(player, q, 0, cheat));
        });

        // Research progress summary (bottom-center-left, like upstream's stats bar).
        int total = Researches.all().size();
        int done = SlimefunStorage.get(player.level().getServer())
                .unlocked(player.getUUID()).size();
        ItemStack stat = new ItemStack(Items.BOOK);
        stat.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal("Researches").setStyle(Style.EMPTY
                        .withColor(ChatFormatting.AQUA).withItalic(false)));
        stat.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(List.of(
                        Component.literal(done + " / " + total + " unlocked")
                                .setStyle(Style.EMPTY.withColor(ChatFormatting.GRAY)
                                        .withItalic(false)))));
        c.getItems().set(48, stat);

        decorate(c);
        open(player, c, actions, title(cheat ? "SLIMEFUN  /  ADMIN INDEX" : "SLIMEFUN  /  FIELD GUIDE"));
    }

    private static volatile List<GuideSection> SECTIONS_NORMAL;
    private static volatile List<GuideSection> SECTIONS_CHEAT;

    /** Drops memoized guide structures (called when addon toggles change). */
    public static void invalidateCaches() {
        SECTIONS_NORMAL = null;
        SECTIONS_CHEAT = null;
    }

    private static List<GuideSection> guideSections(boolean cheat) {
        List<GuideSection> cached = cheat ? SECTIONS_CHEAT : SECTIONS_NORMAL;
        if (cached != null) {
            return cached;
        }
        List<GuideSection> sections = buildSections(cheat);
        if (cheat) {
            SECTIONS_CHEAT = sections;
        } else {
            SECTIONS_NORMAL = sections;
        }
        return sections;
    }

    private static List<GuideSection> buildSections(boolean cheat) {
        List<GuideSection> sections = new ArrayList<>();
        List<String> armorIds = armorIds(cheat);
        sections.add(new GuideSection("@armor", "ARMOR & EQUIPMENT",
                sectionIcon(Items.DIAMOND_CHESTPLATE, "ARMOR & EQUIPMENT",
                        armorIds.size() + " wearable items", "Browse every addon armor set"),
                List.of()));

        List<String> coreGroups = SlimefunData.groups.keySet().stream()
                .filter(group -> (cheat || !Addons.groupDisabled(group))
                        && !isAddonGroup(group))
                .filter(group -> {
                    JsonObject g = SlimefunData.groups.getAsJsonObject(group);
                    return cheat || !g.has("month")
                            || g.get("month").getAsInt() == java.time.LocalDate.now().getMonthValue();
                })
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        if (!coreGroups.isEmpty()) {
            sections.add(new GuideSection("@core", "SLIMEFUN CORE",
                    sectionIcon(Items.NETHER_STAR, "SLIMEFUN CORE",
                            coreGroups.size() + " sections", "Machines, resources and utilities"),
                    coreGroups));
        }

        for (Addons.Addon addon : Addons.all()) {
            if (!cheat && !Addons.isEnabled(addon.id())) {
                continue;
            }
            List<String> groups = groupsForAddon(addon.id());
            if (groups.isEmpty()) {
                continue;
            }
            String title = addon.name().toUpperCase(java.util.Locale.ROOT);
            sections.add(new GuideSection("@addon/" + addon.id(), title,
                    sectionIcon(addonIcon(addon.id(), groups), title,
                            groups.size() + (groups.size() == 1 ? " section" : " sections"),
                            trimDescription(addon.description())),
                    groups));
        }
        return sections;
    }

    private static List<String> groupsForAddon(String addonId) {
        List<String> groups = new ArrayList<>();
        for (String group : SlimefunData.groups.keySet()) {
            if (addonId.equals(addonForGroup(group))) {
                groups.add(group);
            }
        }
        groups.sort(String.CASE_INSENSITIVE_ORDER);
        return groups;
    }

    private static boolean isAddonGroup(String group) {
        return addonForGroup(group) != null;
    }

    private static String addonForGroup(String group) {
        String addon = Addons.addonOfGroup(group);
        if (addon != null) {
            return addon;
        }
        for (String itemId : itemsInGroup(group)) {
            addon = Addons.addonOfItem(itemId);
            if (addon != null) {
                return addon;
            }
        }
        return null;
    }

    private static void openGroupIndex(ServerPlayer player, GuideSection section, int page, boolean cheat) {
        List<String> groups = section.groups();
        SimpleContainer c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        int start = page * INNER_SLOTS.length;
        for (int i = start; i < Math.min(start + INNER_SLOTS.length, groups.size()); i++) {
            String group = groups.get(i);
            JsonObject def = SlimefunData.groups.getAsJsonObject(group);
            int slot = INNER_SLOTS[i - start];
            c.getItems().set(slot, groupIcon(def));
            actions.put(slot, () -> visit(player, cheat, new Category(group, 0)));
        }
        addBackAndHome(player, c, actions, cheat);
        if (page > 0) {
            c.getItems().set(46, navItem(Items.PAPER, "Previous page"));
            actions.put(46, () -> replace(player, cheat, new GroupIndex(section.key(), page - 1)));
        }
        if (start + INNER_SLOTS.length < groups.size()) {
            c.getItems().set(53, navItem(Items.PAPER, "Next page"));
            actions.put(53, () -> replace(player, cheat, new GroupIndex(section.key(), page + 1)));
        }
        c.getItems().set(49, navItem(Items.BOOK, "Sections: " + groups.size()));
        decorate(c);
        open(player, c, actions, title(section.title()));
    }

    private static void openArmor(ServerPlayer player, int page, boolean cheat) {
        List<String> ids = armorIds(cheat);
        SimpleContainer c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        int start = page * INNER_SLOTS.length;
        for (int i = start; i < Math.min(start + INNER_SLOTS.length, ids.size()); i++) {
            String id = ids.get(i);
            int slot = INNER_SLOTS[i - start];
            Researches.Research research = Researches.ofItem(id);
            boolean locked = !cheat && research != null && !Researches.isUnlocked(player, research);
            c.getItems().set(slot, locked ? lockedStack(id, research) : SlimefunItems.stack(id));
            if (locked) {
                actions.put(slot, () -> {
                    Researches.tryUnlock(player, research);
                    openArmor(player, page, cheat);
                });
            } else {
                actions.put(slot, () -> visit(player, cheat, new Recipe(id, 0)));
            }
        }
        addBackAndHome(player, c, actions, cheat);
        if (page > 0) {
            c.getItems().set(46, navItem(Items.PAPER, "Previous page"));
            actions.put(46, () -> replace(player, cheat, new Armor(page - 1)));
        }
        if (start + INNER_SLOTS.length < ids.size()) {
            c.getItems().set(53, navItem(Items.PAPER, "Next page"));
            actions.put(53, () -> replace(player, cheat, new Armor(page + 1)));
        }
        c.getItems().set(49, navItem(Items.CHAINMAIL_CHESTPLATE, "ARMOR  /  " + ids.size() + " items"));
        decorate(c);
        open(player, c, actions, title("ARMOR & EQUIPMENT"));
    }

    private static List<String> armorIds(boolean cheat) {
        List<String> ids = new ArrayList<>();
        for (SlimefunItems.SfItem item : SlimefunItems.all()) {
            if (isArmorItem(item.id(), item.base())
                    && (cheat || !Addons.disabled(item.id()))) {
                ids.add(item.id());
            }
        }
        ids.sort(String.CASE_INSENSITIVE_ORDER);
        return ids;
    }

    private static boolean isArmorItem(String sfId, net.minecraft.world.item.Item base) {
        if (!isArmorBase(base)) {
            return false;
        }
        String id = sfId.toUpperCase(java.util.Locale.ROOT);
        return id.endsWith("_HELMET") || id.endsWith("_CHESTPLATE")
                || id.endsWith("_LEGGINGS") || id.endsWith("_BOOTS")
                || id.endsWith("_HAT") || id.contains("_SPACE_SUIT_");
    }

    private static boolean isArmorBase(net.minecraft.world.item.Item item) {
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath();
        return id.endsWith("_helmet") || id.endsWith("_chestplate")
                || id.endsWith("_leggings") || id.endsWith("_boots")
                || id.equals("turtle_helmet");
    }

    private static ItemStack addonIcon(String addonId, List<String> groups) {
        for (String group : groups) {
            ItemStack icon = groupIcon(SlimefunData.groups.getAsJsonObject(group));
            if (!icon.isEmpty()) {
                return icon;
            }
        }
        return new ItemStack(Items.CHEST);
    }

    private static ItemStack sectionIcon(net.minecraft.world.item.Item icon, String name,
            String count, String hint) {
        return sectionIcon(new ItemStack(icon), name, count, hint);
    }

    private static ItemStack sectionIcon(ItemStack stack, String name, String count, String hint) {
        stack = stack.copy();
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal(name).setStyle(Style.EMPTY.withBold(true).withItalic(false)));
        stack.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(List.of(
                        Component.literal(count).setStyle(Style.EMPTY
                                .withColor(ChatFormatting.AQUA).withItalic(false)),
                        Component.literal(hint).setStyle(Style.EMPTY
                                .withColor(ChatFormatting.GRAY).withItalic(false)),
                        Component.literal("Click to browse").setStyle(Style.EMPTY
                                .withColor(ChatFormatting.GOLD).withItalic(false)))));
        return stack;
    }

    private static String trimDescription(String description) {
        String text = description == null ? "" : description.replaceAll("\\s+", " ").trim();
        int period = text.indexOf(". ");
        return period > 0 ? text.substring(0, period + 1) : text;
    }

    private static Component title(String text) {
        return com.slimefun.fabric.ComputerGui.windowTitle(text, "guide");
    }

    /** SF4 SurvivalSlimefunGuide search: items whose id or name matches the query. */
    public static void openSearch(ServerPlayer player, String query, int page, boolean cheat) {
        visit(player, cheat, new Search(query, page));
    }

    private static void renderSearch(ServerPlayer player, String query, int page, boolean cheat) {
        String q = query.toLowerCase(java.util.Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String group : SlimefunData.groups.keySet()) {
            for (String id : itemsInGroup(group)) {
                if (!cheat && com.slimefun.fabric.Addons.disabled(id)) {
                    continue;
                }
                ItemStack st = SlimefunItems.stack(id);
                if (id.toLowerCase(java.util.Locale.ROOT).contains(q)
                        || st.getHoverName().getString().toLowerCase(java.util.Locale.ROOT)
                                .contains(q)) {
                    matches.add(id);
                }
            }
        }

        SimpleContainer c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        int start = page * INNER_SLOTS.length;
        for (int i = start; i < Math.min(start + INNER_SLOTS.length, matches.size()); i++) {
            int slot = INNER_SLOTS[i - start];
            String id = matches.get(i);
            Researches.Research research = Researches.ofItem(id);
            boolean locked = !cheat && research != null
                    && !Researches.isUnlocked(player, research);
            c.getItems().set(slot, locked ? lockedStack(id, research) : SlimefunItems.stack(id));
            if (locked) {
                actions.put(slot, () -> {
                    Researches.tryUnlock(player, research);
                    renderSearch(player, query, page, cheat);
                });
            } else {
                String id2 = id;
                actions.put(slot, cheat
                        ? () -> giveItem(player, id2)
                        : () -> visit(player, cheat, new Recipe(id2, 0)));
            }
        }

        addBackAndHome(player, c, actions, cheat);
        if (start + INNER_SLOTS.length < matches.size()) {
            c.getItems().set(53, navItem(Items.PAPER, "Next page"));
            actions.put(53, () -> replace(player, cheat, new Search(query, page + 1)));
        }
        if (page > 0) {
            c.getItems().set(46, navItem(Items.PAPER, "Previous page"));
            actions.put(46, () -> replace(player, cheat, new Search(query, page - 1)));
        }

        decorate(c);
        open(player, c, actions, Component.literal("Search: " + query));
    }

    private static void openCategory(ServerPlayer player, String group, int page, boolean cheat) {
        List<String> ids = itemsInGroup(group);
        if (!cheat) {
            ids = new ArrayList<>(ids.stream()
                    .filter(id -> !com.slimefun.fabric.Addons.disabled(id)).toList());
        }
        SimpleContainer c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();

        int start = page * INNER_SLOTS.length;
        for (int i = start; i < Math.min(start + INNER_SLOTS.length, ids.size()); i++) {
            int slot = INNER_SLOTS[i - start];
            String id = ids.get(i);
            Researches.Research research = Researches.ofItem(id);
            boolean locked = !cheat && research != null
                    && !Researches.isUnlocked(player, research);
            c.getItems().set(slot, locked ? lockedStack(id, research) : SlimefunItems.stack(id));
            if (locked) {
                actions.put(slot, () -> {
                    Researches.tryUnlock(player, research);
                    // Instant research (free creative / no animation) unlocks immediately —
                    // open the item page like upstream; otherwise refresh the list.
                    if (Researches.isUnlocked(player, research)) {
                        visit(player, cheat, new Recipe(id, 0));
                    } else {
                        openCategory(player, group, page, cheat);
                    }
                });
            } else {
                String id2 = id;
                actions.put(slot, cheat
                        ? () -> giveItem(player, id2)
                        : () -> visit(player, cheat, new Recipe(id2, 0)));
            }
        }

        addBackAndHome(player, c, actions, cheat);
        int totalPages = Math.max(1, (ids.size() + INNER_SLOTS.length - 1) / INNER_SLOTS.length);
        if (start + INNER_SLOTS.length < ids.size()) {
            c.getItems().set(53, navItem(Items.PAPER, "Next page"));
            actions.put(53, () -> replace(player, cheat, new Category(group, page + 1)));
        }
        if (page > 0) {
            c.getItems().set(46, navItem(Items.PAPER, "Previous page"));
            actions.put(46, () -> replace(player, cheat, new Category(group, page - 1)));
        }
        if (totalPages > 1) {
            c.getItems().set(49, navItem(Items.BOOK, "Page " + (page + 1) + " / " + totalPages));
        }

        JsonObject gDef = SlimefunData.groups.has(group)
                ? SlimefunData.groups.getAsJsonObject(group) : null;
        Component title = gDef != null && gDef.has("name")
                ? SlimefunItems.styled(gDef.getAsJsonObject("name"))
                : Component.literal(group);
        decorate(c);
        open(player, c, actions, cheat
                ? Component.literal("Slimefun Guide (Cheat)") : title);
    }

    private static void openRecipe(ServerPlayer player, Recipe entry, boolean cheat) {
        String itemId = entry.itemId();
        SimpleContainer c = new SimpleContainer(54);
        Map<Integer, Runnable> actions = new HashMap<>();
        c.setItem(0, navItem(Items.ARROW, "Back"));
        actions.put(0, () -> goBack(player, cheat));
        c.setItem(8, navItem(Items.ENDER_EYE, "Guide home"));
        actions.put(8, () -> goHome(player, cheat));
        c.setItem(16, SlimefunItems.stack(itemId));

        List<SlimefunRecipes.GridRecipe> recipes = recipesFor(itemId);
        String title;
        if (recipes.isEmpty()) {
            JsonObject structure = multiblockStructure(itemId);
            if (structure != null) {
                showMultiblock(c, structure);
                title = "Multiblock Structure";
            } else {
                c.setItem(10, namedVanilla(Items.BARRIER, "No crafting recipe — obtained through gameplay"));
                title = "Item";
            }
        } else {
            int recipeIdx = Math.min(entry.index(), recipes.size() - 1);
            SlimefunRecipes.GridRecipe recipe = recipes.get(recipeIdx);
            c.setItem(16, SlimefunItems.stack(itemId, recipe.out().count()));
            for (int i = 0; i < GRID_SLOTS.length; i++) {
                Ingredient ing = recipe.grid()[i];
                if (ing != null) {
                    addDetailStack(player, cheat, itemId, c, actions, GRID_SLOTS[i], ing.stack());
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

        showDisplayRecipes(player, cheat, entry, c, actions);
        open(player, c, actions, Component.literal(title));
    }

    private static void addDetailStack(ServerPlayer player, boolean cheat, String itemId,
            SimpleContainer c, Map<Integer, Runnable> actions, int slot, ItemStack stack) {
        c.setItem(slot, stack);
        String linkedId = SlimefunItems.idOf(stack);
        if (linkedId != null && SlimefunItems.get(linkedId) != null && !linkedId.equals(itemId)) {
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
        List<SlimefunRecipes.GridRecipe> gridRecipes = machine != null
                ? SlimefunRecipes.gridRecipes(recipeType) : SlimefunRecipes.allGrid();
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

    /** All Slimefun item ids in the given group: recipe outputs plus items
     * that declare {@code "group"} in items.json (multiblocks, talismans and
     * other items with no crafting recipe), in registry order. */
    private static final Map<String, List<String>> ITEMS_IN_GROUP_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    private static List<String> itemsInGroup(String group) {
        List<String> cached = ITEMS_IN_GROUP_CACHE.get(group);
        if (cached != null) {
            return cached;
        }
        Set<String> ids = new LinkedHashSet<>();
        for (SlimefunRecipes.GridRecipe r : SlimefunRecipes.allGrid()) {
            if (r.group().equals(group) && r.out().sfId() != null && SlimefunItems.get(r.out().sfId()) != null) {
                ids.add(r.out().sfId());
            }
        }
        for (Map.Entry<String, com.google.gson.JsonElement> e : SlimefunData.items.entrySet()) {
            if (e.getValue().isJsonObject()
                    && group.equals(e.getValue().getAsJsonObject().has("group")
                            ? e.getValue().getAsJsonObject().get("group").getAsString() : null)
                    && SlimefunItems.get(e.getKey()) != null) {
                ids.add(e.getKey());
            }
        }
        List<String> out = java.util.Collections.unmodifiableList(new ArrayList<>(ids));
        ITEMS_IN_GROUP_CACHE.putIfAbsent(group, out);
        return ITEMS_IN_GROUP_CACHE.get(group);
    }

    private static final Map<String, List<SlimefunRecipes.GridRecipe>> RECIPES_FOR_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    public static List<SlimefunRecipes.GridRecipe> recipesFor(String itemId) {
        List<SlimefunRecipes.GridRecipe> cached = RECIPES_FOR_CACHE.get(itemId);
        if (cached != null) {
            return cached;
        }
        List<SlimefunRecipes.GridRecipe> out = new ArrayList<>();
        for (SlimefunRecipes.GridRecipe r : SlimefunRecipes.allGrid()) {
            if (itemId.equals(r.out().sfId())) {
                out.add(r);
            }
        }
        // AlchimiaVitae's AV_ transmutation entries show the Divine Altar recipe for the plain item
        if (out.isEmpty() && itemId.startsWith("AV_")) {
            for (SlimefunRecipes.GridRecipe r : SlimefunRecipes.allGrid()) {
                if ("AV_DIVINE_ALTAR".equals(r.type()) && itemId.substring(3).equals(r.out().sfId())) {
                    out.add(r);
                }
            }
        }
        List<SlimefunRecipes.GridRecipe> fin = java.util.Collections.unmodifiableList(out);
        RECIPES_FOR_CACHE.putIfAbsent(itemId, fin);
        return RECIPES_FOR_CACHE.get(itemId);
    }

    /** machines.json multiblock structure for an item id (ENHANCED_CRAFTING_TABLE
     * -> EnhancedCraftingTable), or null when the item is not a multiblock. */
    private static JsonObject multiblockStructure(String itemId) {
        com.google.gson.JsonElement e = SlimefunData.machines.get(multiblockName(itemId));
        return e != null && e.isJsonObject() && e.getAsJsonObject().has("grid")
                ? e.getAsJsonObject() : null;
    }

    private static String multiblockName(String itemId) {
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

    private static String recipeStationId(String type) {
        if (SlimefunItems.get(type) != null) {
            return type;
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

    /** LockedItemGroup: every researched item of the parent group unlocked. */
    private static boolean allResearched(ServerPlayer player, String parentGroup) {
        for (String id : itemsInGroup(parentGroup)) {
            Researches.Research r = Researches.ofItem(id);
            if (r != null && !Researches.isUnlocked(player, r)) {
                return false;
            }
        }
        return true;
    }

    private static ItemStack groupIcon(JsonObject g) {
        JsonObject icon = g.getAsJsonObject("icon");
        if (icon != null && icon.has("item")) {
            net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getValue(net.minecraft.resources.Identifier
                            .withDefaultNamespace(icon.get("item").getAsString()
                                    .toLowerCase(java.util.Locale.ROOT)));
            if (item != null) {
                ItemStack s = new ItemStack(item);
                s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                        SlimefunItems.styled(g.getAsJsonObject("name")));
                return s;
            }
        }
        if (icon != null && icon.has("sf")) {
            String id = icon.get("sf").getAsString();
            if (SlimefunItems.get(id) != null) {
                ItemStack s = SlimefunItems.stack(id);
                s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                        SlimefunItems.styled(g.getAsJsonObject("name")));
                return s;
            }
        }
        return namedVanilla(Items.CHEST, groupName(g));
    }

    /** SF4 SurvivalSlimefunGuide: locked items show a barrier placeholder with the
     * item name/id and the research cost — the real stack is never revealed. */
    private static ItemStack lockedStack(String id, Researches.Research research) {
        ItemStack s = new ItemStack(Items.BARRIER);
        ItemStack real = SlimefunItems.stack(id);
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                real.getHoverName().copy().setStyle(Style.EMPTY.withItalic(false)));
        List<Component> lore = new ArrayList<>(List.of(
                Component.literal(id).setStyle(Style.EMPTY
                        .withColor(ChatFormatting.GRAY).withItalic(false)),
                Component.literal("LOCKED").setStyle(Style.EMPTY
                        .withColor(ChatFormatting.DARK_RED).withBold(true).withItalic(false)),
                Component.empty(),
                Component.literal("> Click to unlock").setStyle(Style.EMPTY
                        .withColor(ChatFormatting.GREEN).withItalic(false)),
                Component.empty(),
                Component.literal("Requires " + research.cost()
                        + " XP levels").setStyle(Style.EMPTY
                        .withColor(ChatFormatting.GRAY).withItalic(false))));
        s.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(lore));
        return s;
    }

    private static String groupName(JsonObject g) {
        return g.getAsJsonObject("name").get("text").getAsString();
    }

    /** Computer-screen chrome shared with machine GUIs (ComputerGui): black bezel
     *  frame with cyan edge accents, an OS-style title chip top-center, and a
     *  light screen surface filling every unused interior slot. */
    private static void decorate(SimpleContainer c) {
        for (int i = 0; i < 54; i++) {
            int col = i % 9;
            boolean border = i < 9 || i >= 45 || col == 0 || col == 8;
            if (!c.getItem(i).isEmpty()) {
                continue;
            }
            if (i == 4) {
                c.getItems().set(i, com.slimefun.fabric.ComputerGui.titleChip("SLIMEFUN GUIDE"));
            }
            // texture-driven interface: the guide window texture carries frame
            // and surface — dead chrome slots stay empty so content icons float
            // directly on the textured desktop.
        }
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
