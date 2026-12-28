package com.slimefun.fabric.electric;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunMod;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.crafting.AncientAltar;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.item.Gadgets;

/**
 * FluffyMachines electric machines (upstream 40c281f). "in" and "out" state lists are
 * positional: index i is the i-th input/output slot of the machine's menu.
 */
public final class FluffyElectric {

    private FluffyElectric() { }

    public static final int MAX_CHARGING_TIER = 100;
    private static final int SMART_FACTORY_TICKS = 10;
    private static final int DISENCHANT_TICKS = 60;

    private static final int ALTAR_CRAFT_ONCE_SLOT = 7;

    public static boolean owns(String id) {
        if (id == null) {
            return false;
        }
        return switch (id) {
            case "AUTO_CRAFTING_TABLE", "AUTO_ENHANCED_CRAFTING_TABLE", "AUTO_MAGIC_WORKBENCH",
                    "AUTO_ARMOR_FORGE", "AUTO_TABLE_SAW", "AUTO_ANCIENT_ALTAR", "SMART_FACTORY",
                    "ADVANCED_AUTO_DISENCHANTER", "WATER_SPRINKLER", "SUPERHEATED_FURNACE" -> true;
            default -> false;
        };
    }

    /** Sneak right click with an item sets the Auto Crafting Table's target recipe. */
    static boolean selectKey(Player user, Level level, BlockPos pos, String id, InteractionHand hand) {
        if (!"AUTO_CRAFTING_TABLE".equals(id) || hand != InteractionHand.MAIN_HAND
                || !(user instanceof ServerPlayer player) || !player.isShiftKeyDown()) {
            return false;
        }
        ItemStack held = player.getMainHandItem();
        String heldId = SlimefunItems.idOf(held);
        if (held.isEmpty() || heldId != null && (heldId.startsWith("CARGO_NODE")
                || heldId.endsWith("FLUFFY_WRENCH") || heldId.endsWith("DOLLY"))) {
            return false;
        }
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        st.machineState(AutoCrafters.posKey(level, pos))
                .putString("key_item", BuiltInRegistries.ITEM.getKey(held.getItem()).toString());
        st.touchMachines();
        player.sendSystemMessage(Component.literal("Target recipe set to ").append(
                new ItemStack(held.getItem()).getHoverName()));
        return true;
    }

    // ---------------- menu ----------------

    public static void open(ServerPlayer player, String key, String id) {
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        CompoundTag state = st.machineState(key);
        var def = SlimefunItems.get(id);
        String title = def != null ? def.name().getString() : id;
        Map<Integer, ItemStack> icons = new HashMap<>();
        switch (id) {
            case "AUTO_CRAFTING_TABLE" -> {
                icons.put(4, toggle(state));
                String item = state.getStringOr("key_item", "");
                icons.put(16, item.isEmpty()
                        ? icon(Items.BARRIER, "No Recipe", "Sneak and right click the machine",
                                "with an item to set the target recipe")
                        : icon(BuiltInRegistries.ITEM.getValue(Identifier.parse(item)), null,
                                "Sneak and right click the machine",
                                "with an item to change the target recipe"));
            }
            case "AUTO_ENHANCED_CRAFTING_TABLE", "AUTO_MAGIC_WORKBENCH", "AUTO_ARMOR_FORGE",
                    "AUTO_TABLE_SAW" -> icons.put(6, toggle(state));
            case "AUTO_ANCIENT_ALTAR" -> {
                icons.put(6, toggle(state));
                icons.put(ALTAR_CRAFT_ONCE_SLOT,
                        icon(Items.ENCHANTING_TABLE, "Craft Once", "Click to craft recipe once"));
            }
            case "SMART_FACTORY" -> {
                String target = state.getStringOr("recipe", "");
                ItemStack shown = SlimefunItems.get(target) == null
                        ? icon(Items.BARRIER, "Recipe", "Sneak and right click the factory",
                                "with a supported resource to set the recipe")
                        : SlimefunItems.stack(target);
                icons.put(43, shown);
            }
            case "ADVANCED_AUTO_DISENCHANTER" -> icons.put(4, selector(state));
            case "WATER_SPRINKLER" -> {
                boolean water = player.level().getBlockState(Electric.blockPos(key).below()).is(Blocks.WATER);
                icons.put(4, water ? icon(Items.WATER_BUCKET, "Water detected")
                        : icon(Items.BUCKET, "No water found", "Place water under the sprinkler"));
            }
            default -> { }
        }
        MachineMenu.open(player, key, title, icons,
                (slot, button, type, sp, k) -> click(sp, k, id, slot));
    }

    /** Returns true when the click was a button press and must not move items. */
    public static boolean click(ServerPlayer player, String key, String id, int slot) {
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        CompoundTag state = st.machineState(key);
        int toggleSlot = "AUTO_CRAFTING_TABLE".equals(id) ? 4 : 6;
        boolean toggles = switch (id) {
            case "AUTO_CRAFTING_TABLE", "AUTO_ENHANCED_CRAFTING_TABLE", "AUTO_MAGIC_WORKBENCH",
                    "AUTO_ARMOR_FORGE", "AUTO_TABLE_SAW", "AUTO_ANCIENT_ALTAR" -> true;
            default -> false;
        };
        if (toggles && slot == toggleSlot) {
            state.putBoolean("enabled", !state.getBooleanOr("enabled", false));
        } else if ("AUTO_ANCIENT_ALTAR".equals(id) && slot == ALTAR_CRAFT_ONCE_SLOT) {
            state.putBoolean("craft_once", true);
            st.touchMachines();
            return true;
        } else if ("ADVANCED_AUTO_DISENCHANTER".equals(id) && slot == 4) {
            cycleEnchant(state);
        } else {
            if ("ADVANCED_AUTO_DISENCHANTER".equals(id) && slot == 19) {
                state.remove("selection");
                st.touchMachines();
            }
            return false;
        }
        st.touchMachines();
        open(player, key, id);
        return true;
    }

    private static ItemStack toggle(CompoundTag state) {
        return state.getBooleanOr("enabled", false)
                ? icon(Items.REDSTONE, "Enabled: yes", "Click to disable this machine")
                : icon(Items.GUNPOWDER, "Enabled: no", "Click to enable this machine");
    }

    private static ItemStack icon(Item item, String name, String... lore) {
        ItemStack stack = new ItemStack(item);
        if (name != null) {
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        }
        stack.set(DataComponents.LORE, new ItemLore(
                java.util.Arrays.stream(lore).<Component>map(Component::literal).toList()));
        return stack;
    }

    // ---------------- item transport ----------------

    /**
     * Input indices that item transport may put {@code stack} into, in fill order.
     * Null when the machine has no upstream routing rule.
     */
    static int[] inputRoute(String id, CompoundTag state, ItemStack stack) {
        ListTag in = state.getListOrEmpty("in");
        return switch (id) {
            case "AUTO_CRAFTING_TABLE", "AUTO_ENHANCED_CRAFTING_TABLE", "AUTO_ARMOR_FORGE" ->
                    occupied(in, 0, 9);
            case "AUTO_MAGIC_WORKBENCH", "AUTO_ANCIENT_ALTAR" -> stack.getMaxStackSize() == 1
                    ? java.util.stream.IntStream.range(0, 9).toArray() : occupied(in, 0, 9);
            case "SMART_FACTORY" -> stack.is(Items.COAL) ? new int[] {0, 1, 2} : occupied(in, 3, 12);
            case "ADVANCED_AUTO_DISENCHANTER" -> new int[] {stack.is(Items.BOOK) ? 1 : 0};
            case "SUPERHEATED_FURNACE" -> new int[] {0};
            default -> null;
        };
    }

    /** Occupied indices, smallest stack first. */
    private static int[] occupied(ListTag in, int from, int to) {
        List<int[]> found = new ArrayList<>();
        for (int i = from; i < to && i < in.size(); i++) {
            ItemStack cur = Electric.decodeStack(in.getCompoundOrEmpty(i));
            if (!cur.isEmpty()) {
                found.add(new int[] {i, cur.getCount()});
            }
        }
        found.sort(Comparator.comparingInt(a -> a[1]));
        return found.stream().mapToInt(a -> a[0]).toArray();
    }

    /** Routed cargo insertion; returns the rest, or null when the machine has no routing rule. */
    public static ItemStack insert(String id, CompoundTag state, ItemStack stack) {
        int[] route = inputRoute(id, state, stack);
        if (route == null) {
            return null;
        }
        ListTag in = state.getListOrEmpty("in");
        ItemStack rest = stack.copy();
        for (int i : route) {
            if (rest.isEmpty()) {
                break;
            }
            ItemStack cur = i < in.size() ? Electric.decodeStack(in.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty()) {
                int move = Math.min(rest.getCount(), rest.getMaxStackSize());
                Electric.writeSlot(in, i, rest.copyWithCount(move));
                rest.shrink(move);
            } else if (ItemStack.isSameItemSameComponents(cur, rest)) {
                int move = Math.min(rest.getCount(), cur.getMaxStackSize() - cur.getCount());
                cur.grow(move);
                rest.shrink(move);
                Electric.writeSlot(in, i, cur);
            }
        }
        state.put("in", in);
        return rest;
    }

    // ---------------- ticking ----------------

    /** One Slimefun tick of a powered machine; true when the configured energy is drawn. */
    static boolean tick(SlimefunStorage st, ServerLevel level, String pos, String id, CompoundTag state) {
        return switch (id) {
            case "AUTO_CRAFTING_TABLE" -> {
                if (enabled(state)) {
                    vanillaCraft(st, level, state);
                }
                yield false; // upstream requires the charge but never removes it
            }
            case "AUTO_ENHANCED_CRAFTING_TABLE" -> enabled(state)
                    && gridCraft(st, state, "ENHANCED_CRAFTING_TABLE");
            case "AUTO_MAGIC_WORKBENCH" -> enabled(state) && gridCraft(st, state, "MAGIC_WORKBENCH");
            case "AUTO_ARMOR_FORGE" -> enabled(state) && gridCraft(st, state, "ARMOR_FORGE");
            case "AUTO_TABLE_SAW" -> {
                if (enabled(state)) {
                    tableSaw(st, state);
                }
                yield false; // upstream requires the charge but never removes it
            }
            case "AUTO_ANCIENT_ALTAR" -> altar(st, state);
            case "SMART_FACTORY" -> smartFactory(st, state);
            case "ADVANCED_AUTO_DISENCHANTER" -> disenchant(st, state);
            case "WATER_SPRINKLER" -> {
                sprinkle(st, level, pos);
                yield false; // charge is drawn per crop
            }
            default -> false;
        };
    }

    private static boolean enabled(CompoundTag state) {
        return state.getBooleanOr("enabled", false);
    }

    private static ItemStack[] slots(CompoundTag state, String section, int size) {
        ListTag list = state.getListOrEmpty(section);
        ItemStack[] items = new ItemStack[size];
        for (int i = 0; i < size; i++) {
            items[i] = i < list.size() ? Electric.decodeStack(list.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
        }
        return items;
    }

    private static void save(SlimefunStorage st, CompoundTag state, String section, ItemStack[] items) {
        ListTag list = state.getListOrEmpty(section);
        for (int i = 0; i < items.length; i++) {
            Electric.writeSlot(list, i, items[i]);
        }
        state.put(section, list);
        st.touchMachines();
    }

    /** Pushes every result into the first {@code outputs} output slots, or nothing at all. */
    private static boolean push(SlimefunStorage st, CompoundTag state, int outputs, ItemStack... results) {
        CompoundTag staged = new CompoundTag();
        staged.put("out", state.getListOrEmpty("out").copy());
        for (ItemStack result : results) {
            if (!Electric.insertIntoMachineList(staged, "out", result, outputs).isEmpty()) {
                return false;
            }
        }
        state.put("out", staged.getListOrEmpty("out"));
        st.touchMachines();
        return true;
    }

    /** The crafted result plus the empty buckets and bottles left by vanilla ingredients. */
    private static ItemStack[] withRemainders(ItemStack result, ItemStack[] grid) {
        List<ItemStack> results = new ArrayList<>(List.of(result));
        for (ItemStack item : grid) {
            if (!item.isEmpty() && SlimefunItems.idOf(item) == null) {
                var remainder = item.getItem().getCraftingRemainder(item);
                if (remainder != null) {
                    results.add(remainder.create());
                }
            }
        }
        return results.toArray(ItemStack[]::new);
    }

    private static void consumeGrid(SlimefunStorage st, CompoundTag state, ItemStack[] grid) {
        for (int i = 0; i < grid.length; i++) {
            ItemStack item = grid[i];
            // Horizons seals catalyze without being consumed — except in the
            // altar's catalyst slot, where the previous seal is genuinely spent.
            if (i != 4 && com.slimefun.fabric.crafting.Ingredient.isSeal(SlimefunItems.idOf(item))) {
                continue;
            }
            if (!item.isEmpty()) {
                item.shrink(1);
            }
        }
        save(st, state, "in", grid);
    }

    // ---- Auto Crafting Table: vanilla recipes chosen by key item ----

    private static boolean vanillaCraft(SlimefunStorage st, ServerLevel level, CompoundTag state) {
        String key = state.getStringOr("key_item", "");
        if (key.isEmpty()) {
            return false;
        }
        ItemStack[] grid = slots(state, "in", 9);
        List<ItemStack> present = new ArrayList<>();
        for (ItemStack item : grid) {
            if (item.isEmpty()) {
                continue;
            }
            if (item.getCount() == 1 || SlimefunItems.idOf(item) != null || SlimefunMod.isGuideBook(item)) {
                return false;
            }
            present.add(item);
        }
        if (present.isEmpty()) {
            return false;
        }
        Item target = BuiltInRegistries.ITEM.getValue(Identifier.parse(key));
        // transmute recipes can only be assembled from their real ingredients
        CraftingInput input = CraftingInput.of(present.size(), 1, present);
        ItemStack result = ItemStack.EMPTY;
        List<CraftingRecipe> shapeless = new ArrayList<>();
        for (RecipeHolder<?> holder : level.getServer().getRecipeManager().getRecipes()) {
            if (!(holder.value() instanceof CraftingRecipe recipe) || recipe.isSpecial()) {
                continue;
            }
            if (!(recipe instanceof ShapedRecipe)) {
                shapeless.add(recipe);
            } else if (matchesInOrder(recipe.placementInfo().ingredients(), present)) {
                ItemStack out = recipe.assemble(input);
                if (out.is(target)) {
                    result = out;
                    break;
                }
            }
        }
        for (CraftingRecipe recipe : shapeless) {
            if (result.isEmpty() && matchesAnyOrder(recipe.placementInfo().ingredients(), present)) {
                ItemStack out = recipe.assemble(input);
                if (out.is(target)) {
                    result = out;
                }
            }
        }
        if (result.isEmpty() || !push(st, state, 2, withRemainders(result, grid))) {
            return false;
        }
        consumeGrid(st, state, grid);
        return true;
    }

    private static boolean matchesInOrder(List<Ingredient> ingredients, List<ItemStack> items) {
        if (ingredients.size() != items.size()) {
            return false;
        }
        for (int i = 0; i < items.size(); i++) {
            if (!ingredients.get(i).test(items.get(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesAnyOrder(List<Ingredient> ingredients, List<ItemStack> items) {
        if (ingredients.size() != items.size()) {
            return false;
        }
        List<ItemStack> left = new ArrayList<>(items);
        for (Ingredient ingredient : ingredients) {
            int match = -1;
            for (int i = 0; i < left.size() && match < 0; i++) {
                if (ingredient.test(left.get(i))) {
                    match = i;
                }
            }
            if (match < 0) {
                return false;
            }
            left.remove(match);
        }
        return true;
    }

    // ---- shaped Slimefun crafters ----

    private static SlimefunRecipes.GridRecipe matchGrid(ItemStack[] grid, String type) {
        for (SlimefunRecipes.GridRecipe recipe : SlimefunRecipes.gridRecipes(type)) {
            boolean match = recipe.out() != null;
            for (int i = 0; i < 9 && match; i++) {
                var ingredient = i < recipe.grid().length ? recipe.grid()[i] : null;
                match = ingredient == null ? grid[i].isEmpty()
                        : !grid[i].isEmpty() && grid[i].getCount() >= ingredient.count()
                                && ingredient.matchesIgnoreCount(grid[i]);
            }
            if (match) {
                return recipe;
            }
        }
        return null;
    }

    private static boolean gridCraft(SlimefunStorage st, CompoundTag state, String type) {
        ItemStack[] grid = slots(state, "in", 9);
        var recipe = matchGrid(grid, type);
        if (recipe == null) {
            return false;
        }
        for (int i = 0; i < 9; i++) {
            var need = i < recipe.grid().length ? recipe.grid()[i] : null;
            if (need != null && !com.slimefun.fabric.crafting.Ingredient.isSeal(need.sfId())
                    && grid[i].getMaxStackSize() != 1 && grid[i].getCount() <= need.count()) {
                return false;
            }
        }
        if (!push(st, state, 2, recipe.out().stack())) {
            return false;
        }
        for (int i = 0; i < 9; i++) {
            var need = i < recipe.grid().length ? recipe.grid()[i] : null;
            // Horizons seals catalyze the craft without being consumed by it.
            if (need != null && !grid[i].isEmpty()
                    && !com.slimefun.fabric.crafting.Ingredient.isSeal(need.sfId())) {
                grid[i].shrink(need.count());
            }
        }
        save(st, state, "in", grid);
        return true;
    }

    private static boolean altar(SlimefunStorage st, CompoundTag state) {
        boolean once = state.getBooleanOr("craft_once", false);
        if (!once && !enabled(state)) {
            return false;
        }
        if (once) {
            state.remove("craft_once");
            st.touchMachines();
        }
        ItemStack[] grid = slots(state, "in", 9);
        for (int i = 0; i < grid.length; i++) {
            ItemStack item = grid[i];
            // ring seals are never consumed, so a lone one is enough — the
            // keep-one-template rule only applies to ingredients the rite eats.
            boolean ringSeal = i != 4 && com.slimefun.fabric.crafting.Ingredient.isSeal(SlimefunItems.idOf(item));
            if (item.isEmpty() || !once && !ringSeal && item.getCount() == 1 && item.getMaxStackSize() != 1) {
                return false;
            }
        }
        String catalyst = SlimefunItems.idOf(grid[4]);
        if (catalyst == null && !grid[4].getComponentsPatch().isEmpty()) {
            return false;
        }
        ItemStack result;
        if (catalyst != null && catalyst.startsWith("FILLED_") && catalyst.endsWith("_SOUL_JAR")) {
            result = isJarRing(grid) ? AncientAltar.brokenSpawner(
                    catalyst.substring("FILLED_".length(), catalyst.length() - "_SOUL_JAR".length()))
                    : ItemStack.EMPTY;
        } else {
            var recipe = matchGrid(grid, "ANCIENT_ALTAR");
            result = recipe == null ? ItemStack.EMPTY : AncientAltar.ritualOutput(recipe, grid[4]);
        }
        if (result.isEmpty() || !push(st, state, 2, result)) {
            return false;
        }
        consumeGrid(st, state, grid);
        return true;
    }

    /** Iron bars and earth runes alternating around the pedestals, starting top-left. */
    private static boolean isJarRing(ItemStack[] grid) {
        int[] ring = {0, 1, 2, 5, 8, 7, 6, 3};
        for (int i = 0; i < ring.length; i++) {
            ItemStack item = grid[ring[i]];
            boolean matches = i % 2 == 0
                    ? item.is(Items.IRON_BARS) && SlimefunItems.idOf(item) == null
                    : "ANCIENT_RUNE_EARTH".equals(SlimefunItems.idOf(item));
            if (!matches) {
                return false;
            }
        }
        return true;
    }

    // ---- Auto Table Saw ----

    private static void tableSaw(SlimefunStorage st, CompoundTag state) {
        ItemStack[] in = slots(state, "in", 1);
        if (in[0].isEmpty() || SlimefunItems.idOf(in[0]) != null) {
            return;
        }
        ItemStack result = ItemStack.EMPTY;
        if (in[0].is(ItemTags.PLANKS)) {
            result = new ItemStack(Items.STICK, 4);
        } else if (in[0].is(ItemTags.LOGS)) {
            String log = BuiltInRegistries.ITEM.getKey(in[0].getItem()).getPath().replace("stripped_", "");
            Item planks = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(
                    log.substring(0, log.lastIndexOf('_')) + "_planks"));
            if (planks != Items.AIR) {
                result = new ItemStack(planks, 8);
            }
        }
        if (!result.isEmpty() && push(st, state, 2, result)) {
            in[0].shrink(1);
            save(st, state, "in", in);
        }
    }

    // ---- Smart Factory ----

    private static boolean smartFactory(SlimefunStorage st, CompoundTag state) {
        String target = state.getStringOr("recipe", "");
        var variations = MachineSpecials.smartRecipes().get(target);
        ItemStack result = variations == null ? ItemStack.EMPTY : SlimefunItems.stack(target);
        Map<Integer, Integer> consume = null;
        ItemStack[] in = slots(state, "in", 12);
        if (!result.isEmpty()) {
            for (var variation : variations) {
                consume = matchFactory(in, variation);
                if (consume != null) {
                    break;
                }
            }
            // Horizons: seal-gated recipes need a high-enough seal present in the
            // factory as a catalyst; it is never consumed.
            if (consume != null && !factorySealsPresent(target, in)) {
                consume = null;
            }
        }
        CompoundTag staged = new CompoundTag();
        staged.put("out", state.getListOrEmpty("out").copy());
        if (consume == null || !Electric.insertIntoMachineList(staged, "out", result, 2).isEmpty()) {
            if (state.getIntOr("progress", 0) != 0) {
                state.putInt("progress", 0);
                st.touchMachines();
            }
            return false;
        }
        int progress = state.getIntOr("progress", 0);
        state.putInt("progress_max", SMART_FACTORY_TICKS);
        if (progress < SMART_FACTORY_TICKS) {
            state.putInt("progress", progress + 1);
            st.touchMachines();
            return true;
        }
        state.put("out", staged.getListOrEmpty("out"));
        for (var e : consume.entrySet()) {
            in[e.getKey()].shrink(e.getValue());
        }
        state.putInt("progress", 0);
        save(st, state, "in", in);
        return false;
    }

    /** Every seal the target's recipe tree requires is present at an equal-or-higher tier. */
    private static boolean factorySealsPresent(String target, ItemStack[] in) {
        for (String required : MachineSpecials.smartSealsFor(target)) {
            boolean found = false;
            for (ItemStack stack : in) {
                String id = SlimefunItems.idOf(stack);
                if (com.slimefun.fabric.crafting.Ingredient.isSeal(id)
                        && com.slimefun.fabric.crafting.Ingredient.sealTier(id) >= 0
                        && com.slimefun.fabric.crafting.Ingredient.sealTier(id)
                                >= com.slimefun.fabric.crafting.Ingredient.sealTier(required)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    /** Slot to amount; every stack except coal keeps one template item behind. */
    private static Map<Integer, Integer> matchFactory(ItemStack[] in, Map<String, Integer> recipe) {
        Map<Integer, Integer> consume = new HashMap<>();
        for (var e : recipe.entrySet()) {
            boolean found = false;
            for (int i = 0; i < in.length && !found; i++) {
                int spare = "mc:COAL".equals(e.getKey()) ? 0 : 1;
                if (!in[i].isEmpty() && !consume.containsKey(i) && in[i].getCount() >= e.getValue() + spare
                        && MachineSpecials.smartMatches(e.getKey(), in[i])) {
                    consume.put(i, e.getValue());
                    found = true;
                }
            }
            if (!found) {
                return null;
            }
        }
        return consume;
    }

    // ---- Advanced Auto Disenchanter ----

    private static List<Holder<Enchantment>> enchantments(ItemStack item) {
        if (item.isEmpty() || !MachineSpecials.disenchantable(item)) {
            return List.of();
        }
        return EnchantmentHelper.getEnchantmentsForCrafting(item).keySet().stream()
                .sorted(Comparator.comparing(Holder::getRegisteredName))
                .toList();
    }

    private static void cycleEnchant(CompoundTag state) {
        int count = enchantments(slots(state, "in", 1)[0]).size();
        int next = state.getIntOr("selection", -1) + 1;
        if (next >= count) {
            state.remove("selection");
        } else {
            state.putInt("selection", next);
        }
    }

    private static ItemStack selector(CompoundTag state) {
        ItemStack item = slots(state, "in", 1)[0];
        List<Holder<Enchantment>> found = enchantments(item);
        if (item.isEmpty()) {
            return icon(Items.ENCHANTED_BOOK, "Enchant Selector", "Place an item into the item slot first");
        }
        if (found.isEmpty()) {
            return icon(Items.ENCHANTED_BOOK, "Enchant Selector", "This item has no available disenchants!");
        }
        int selected = state.getIntOr("selection", -1);
        List<String> lore = new ArrayList<>();
        lore.add("Click to cycle through enchants");
        lore.add((selected < 0 ? "> " : "- ") + "None");
        for (int i = 0; i < found.size(); i++) {
            int lvl = EnchantmentHelper.getEnchantmentsForCrafting(item).getLevel(found.get(i));
            lore.add((selected == i ? "> " : "- ") + Enchantment.getFullname(found.get(i), lvl).getString());
        }
        return icon(Items.ENCHANTED_BOOK, "Enchant Selector", lore.toArray(String[]::new));
    }

    private static boolean disenchant(SlimefunStorage st, CompoundTag state) {
        int selected = state.getIntOr("selection", -1);
        ItemStack[] in = slots(state, "in", 2);
        List<Holder<Enchantment>> found = enchantments(in[0]);
        ItemStack[] out = slots(state, "out", 2);
        if (selected < 0 || selected >= found.size() || !out[0].isEmpty() || !out[1].isEmpty()
                || !"ANCIENT_BOOK".equals(SlimefunItems.idOf(in[1]))) {
            return false;
        }
        int progress = state.getIntOr("progress", 0);
        state.putInt("progress_max", DISENCHANT_TICKS);
        if (progress < DISENCHANT_TICKS) {
            state.putInt("progress", progress + 1);
            st.touchMachines();
            return true;
        }
        Holder<Enchantment> enchantment = found.get(selected);
        ItemStack item = in[0].copyWithCount(1);
        int lvl = EnchantmentHelper.getEnchantmentsForCrafting(item).getLevel(enchantment);
        ItemEnchantments.Mutable remaining = new ItemEnchantments.Mutable(
                EnchantmentHelper.getEnchantmentsForCrafting(item));
        remaining.removeIf(enchantment::equals);
        EnchantmentHelper.setEnchantments(item, remaining.toImmutable());
        ItemEnchantments.Mutable stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        stored.set(enchantment, lvl);
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        book.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
        save(st, state, "out", new ItemStack[] {item, book});
        in[0].shrink(1);
        in[1].shrink(1);
        state.putInt("progress", 0);
        state.remove("selection");
        save(st, state, "in", in);
        return false;
    }

    // ---- Water Sprinkler ----

    private static void sprinkle(SlimefunStorage st, ServerLevel level, String pos) {
        BlockPos center = Electric.blockPos(pos);
        if (!level.getBlockState(center.below()).is(Blocks.WATER)) {
            return;
        }
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-2, 0, -2), center.offset(2, 0, 2))) {
            level.sendParticles(ParticleTypes.SPLASH, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5,
                    4, 0.1, 0.1, 0.1, 0.0);
            BlockState block = level.getBlockState(p);
            IntegerProperty age = age(block);
            if (age == null) {
                continue;
            }
            if (level.getRandom().nextBoolean()) {
                grow(level, p, block, age);
            }
            st.setCharge(pos, Math.max(0, st.charge(pos) - Electric.machine("WATER_SPRINKLER").energy()));
        }
    }

    private static IntegerProperty age(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof IntegerProperty integer && property.getName().equals("age")) {
                return integer;
            }
        }
        return null;
    }

    private static void grow(ServerLevel level, BlockPos pos, BlockState state, IntegerProperty age) {
        if (state.is(Blocks.SUGAR_CANE)) {
            for (int i = 1; i < 3; i++) {
                BlockPos above = pos.above(i);
                if (level.getBlockState(above).isAir()) {
                    level.setBlockAndUpdate(above, Blocks.SUGAR_CANE.defaultBlockState());
                    return;
                }
                if (!level.getBlockState(above).is(Blocks.SUGAR_CANE)) {
                    return;
                }
            }
            return;
        }
        int current = state.getValue(age);
        if (age.getPossibleValues().contains(current + 1)) {
            level.setBlock(pos, state.setValue(age, current + 1), 3);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.5,
                    pos.getZ() + 0.5, 4, 0.1, 0.1, 0.1, 0.0);
        }
    }

    // ---- Advanced Charging Bench ----

    static int chargingTier(CompoundTag state) {
        return state.getIntOr("tier", 0);
    }

    static boolean chargingBench(SlimefunStorage st, CompoundTag state) {
        float amount = 5 + 5 * chargingTier(state);
        ItemStack[] in = slots(state, "in", 2);
        for (int i = 0; i < in.length; i++) {
            ItemStack item = in[i];
            if (item.isEmpty() || SlimefunItems.idOf(item) == null) {
                continue;
            }
            if (Gadgets.isRechargeable(item)) {
                if (item.getCount() == 1 && Gadgets.addCharge(item, amount)) {
                    save(st, state, "in", in);
                    return true;
                }
                if (push(st, state, 2, item.copy())) {
                    in[i] = ItemStack.EMPTY;
                    save(st, state, "in", in);
                }
                return false;
            }
            if (push(st, state, 2, item.copy())) {
                in[i] = ItemStack.EMPTY;
                save(st, state, "in", in);
            }
        }
        return false;
    }

    /** ACB Upgrade Card right click; the card always owns the click. */
    public static void upgradeChargingBench(ServerPlayer player, BlockPos pos, ItemStack card) {
        if (!"ADVANCED_CHARGING_BENCH".equals(SlimefunBlocks.idAt(player.level(), pos))) {
            player.sendSystemMessage(Component.literal(
                    "You can only use this card on an Advanced Charging Bench"));
            return;
        }
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        CompoundTag state = st.machineState(AutoCrafters.posKey(player.level(), pos));
        int tier = chargingTier(state);
        if (tier >= MAX_CHARGING_TIER) {
            player.sendSystemMessage(Component.literal(
                    "This Advanced Charging Bench is maxed (Tier 100)"));
            return;
        }
        state.putInt("tier", tier + 1);
        st.touchMachines();
        card.shrink(1);
        player.sendSystemMessage(Component.literal(
                "This Advanced Charging Bench has been upgraded! Tier: " + (tier + 1)));
    }
}
