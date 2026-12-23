package com.slimefun.fabric;

import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * FluffyMachines' specialty electric machines. Unlike the generic Slimefun
 * electric machine runtime these machines have upstream-specific grids,
 * toggle state and processing rules, so their inventories are direct
 * machine-state views and their energy use is deducted from the same
 * regulator/capacitor network traversal used by FluffyMachines' other
 * specialty blocks.
 *
 * <p>Implemented upstream behavior: the vanilla Auto Crafting Table key item
 * and compressed shaped/shapeless matching; shaped Auto Armor Forge, Auto
 * Magic Workbench, Auto Enhanced Crafting Table and Auto Ancient Altar;
 * dynamic Auto Table Saw recipes; Advanced Charging Bench tiers and upgrade
 * cards; the 60-progress-tick Advanced Auto Disenchanter; cobblestone dust
 * fabrication; dust recycling; and the radius-2 Water Sprinkler.
 */
final class FluffyMachinesSpecialMachines {

    private static final int[] GRID_INPUT_MENU = {19, 20, 21, 28, 29, 30, 37, 38, 39};
    private static final int[] GRID_OUTPUT_MENU = {33, 34};
    private static final int[] VANILLA_OUTPUT_MENU = {42, 43};
    private static final int[] DEFAULT_INPUT_MENU = {19, 20};
    private static final int[] DEFAULT_OUTPUT_MENU = {24, 25};
    private static final int[] EMPTY_MENU = {};
    private static final String[] DUSTS = {
        "COPPER_DUST", "GOLD_DUST", "IRON_DUST", "LEAD_DUST", "ALUMINUM_DUST",
        "ZINC_DUST", "TIN_DUST", "MAGNESIUM_DUST", "SILVER_DUST"};

    private record Layout(int[] inputMenu, int[] outputMenu, int toggleSlot, int keySlot,
            int selectionSlot, int progressSlot) {}

    private static final Layout GRID_LAYOUT = new Layout(GRID_INPUT_MENU, GRID_OUTPUT_MENU, 6, -1, -1, -1);
    private static final Layout VANILLA_LAYOUT = new Layout(GRID_INPUT_MENU, VANILLA_OUTPUT_MENU, 4, 16, -1, 23);
    private static final Layout TABLE_SAW_LAYOUT = new Layout(new int[]{29}, GRID_OUTPUT_MENU, 6, -1, -1, -1);
    private static final Layout DEFAULT_LAYOUT = new Layout(DEFAULT_INPUT_MENU, DEFAULT_OUTPUT_MENU, -1, -1, -1, 22);
    private static final Layout DISENCHANT_LAYOUT = new Layout(new int[]{19, 25}, new int[]{31, 40}, -1, -1, 4, 13);
    private static final Layout SPRINKLER_LAYOUT = new Layout(EMPTY_MENU, EMPTY_MENU, -1, -1, -1, 4);

    private static final Set<String> IDS = Set.of(
            "AUTO_CRAFTING_TABLE", "AUTO_ANCIENT_ALTAR", "AUTO_ARMOR_FORGE",
            "AUTO_MAGIC_WORKBENCH", "AUTO_ENHANCED_CRAFTING_TABLE", "AUTO_TABLE_SAW",
            "ADVANCED_CHARGING_BENCH", "ADVANCED_AUTO_DISENCHANTER",
            "ELECTRIC_DUST_FABRICATOR", "ELECTRIC_DUST_RECYCLER", "WATER_SPRINKLER");

    private FluffyMachinesSpecialMachines() {}

    // ---------------- registry-aware item codec ----------------
    // Enchantment components hold registry holders, so plain NbtOps cannot
    // decode them (enchanted items silently decode to empty). Machine item
    // state therefore uses a registry-aware RegistryOps captured from the
    // running server; encoding works even before capture because reference
    // holders always serialize as their key.

    private static net.minecraft.core.HolderLookup.Provider registries;
    private static net.minecraft.resources.RegistryOps<net.minecraft.nbt.Tag> cachedOps;

    private static void captureRegistries(MinecraftServer server) {
        if (server != null && registries != server.registryAccess()) {
            registries = server.registryAccess();
            cachedOps = net.minecraft.resources.RegistryOps.create(
                    net.minecraft.nbt.NbtOps.INSTANCE, registries);
        }
    }

    private static com.mojang.serialization.DynamicOps<net.minecraft.nbt.Tag> ops() {
        return cachedOps != null ? cachedOps : net.minecraft.nbt.NbtOps.INSTANCE;
    }

    static net.minecraft.nbt.CompoundTag encodeStack(ItemStack stack) {
        if (stack.isEmpty()) {
            return new net.minecraft.nbt.CompoundTag();
        }
        return (net.minecraft.nbt.CompoundTag) ItemStack.OPTIONAL_CODEC.encodeStart(ops(), stack)
                .result().orElse(new net.minecraft.nbt.CompoundTag());
    }

    static ItemStack decodeStack(net.minecraft.nbt.CompoundTag tag) {
        if (tag.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return ItemStack.OPTIONAL_CODEC.parse(ops(), tag).result().orElse(ItemStack.EMPTY);
    }

    static boolean isSpecial(String id) {
        return IDS.contains(id);
    }

    private static Layout layout(String id) {
        return switch (id) {
            case "AUTO_CRAFTING_TABLE" -> VANILLA_LAYOUT;
            case "AUTO_TABLE_SAW" -> TABLE_SAW_LAYOUT;
            case "ADVANCED_AUTO_DISENCHANTER" -> DISENCHANT_LAYOUT;
            case "ADVANCED_CHARGING_BENCH", "ELECTRIC_DUST_FABRICATOR",
                    "ELECTRIC_DUST_RECYCLER" -> DEFAULT_LAYOUT;
            case "WATER_SPRINKLER" -> SPRINKLER_LAYOUT;
            default -> GRID_LAYOUT;
        };
    }

    private static int energy(String id) {
        return switch (id) {
            case "ADVANCED_AUTO_DISENCHANTER" -> 1024;
            case "ELECTRIC_DUST_FABRICATOR" -> 256;
            case "ELECTRIC_DUST_RECYCLER" -> 32;
            case "WATER_SPRINKLER" -> 16;
            case "ADVANCED_CHARGING_BENCH" -> 10;
            default -> 128;
        };
    }

    static boolean use(ServerPlayer player, ServerLevel level, BlockPos pos, String id) {
        if (!isSpecial(id) || !Addons.isEnabled("fluffymachines")
                || SlimefunItems.disabledFor(level.getServer(), id)
                || !Researches.isUnlocked(player, id)) {
            return false;
        }
        captureRegistries(level.getServer());
        String key = key(level, pos);
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        CompoundTag state = storage.machineState(key);
        ItemStack held = player.getMainHandItem();

        if ("AUTO_CRAFTING_TABLE".equals(id) && player.isShiftKeyDown()) {
            if (held.isEmpty() || SlimefunItems.idOf(held) != null) {
                player.sendSystemMessage(Component.literal("You can only key vanilla crafting results"));
            } else {
                state.putString("recipe_item", BuiltInRegistries.ITEM.getKey(held.getItem()).toString());
                storage.touchMachines();
                player.sendSystemMessage(Component.literal("Target recipe set to ")
                        .append(held.getHoverName()));
            }
            return true;
        }

        if ("ADVANCED_CHARGING_BENCH".equals(id)
                && "ACB_UPGRADE_CARD".equals(SlimefunItems.idOf(held))) {
            int tier = state.getIntOr("tier", 0);
            if (tier >= 100) {
                player.sendSystemMessage(Component.literal("This Advanced Charging Bench is maxed (Tier 100)"));
                return true;
            }
            state.putInt("tier", tier + 1);
            storage.touchMachines();
            held.shrink(1);
            player.sendSystemMessage(Component.literal("This Advanced Charging Bench has been upgraded! Tier: " + (tier + 1)));
            return true;
        }

        Layout l = layout(id);
        player.openMenu(new SimpleMenuProvider(
                (sync, inv, user) -> new SpecialMenu(sync, inv, key, id, l),
                Component.literal(displayTitle(id))));
        return true;
    }

    private static String displayTitle(String id) {
        SlimefunItems.SfItem def = SlimefunItems.get(id);
        return def != null ? def.name().getString() : id;
    }

    // ---------------- machine ticking ----------------

    static void tick(MinecraftServer server) {
        captureRegistries(server);
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        for (Map.Entry<String, String> entry : blocks.entrySet()) {
            String id = entry.getValue();
            if (!isSpecial(id) || SlimefunItems.disabledFor(server, id)) {
                continue;
            }
            ServerLevel level = levelFor(server, entry.getKey());
            if (level == null || !level.isLoaded(blockPos(entry.getKey()))) {
                continue;
            }
            tickMachine(storage, blocks, level, entry.getKey(), id);
        }
        storage.touchMachines();
    }

    private static void tickMachine(SlimefunStorage storage, Map<String, String> blocks,
            ServerLevel level, String key, String id) {
        CompoundTag state = storage.machineState(key);
        if ("WATER_SPRINKLER".equals(id)) {
            sprinkler(storage, blocks, level, key, state);
            return;
        }
        if (!state.getBooleanOr("enabled", false) && usesToggle(id)) {
            return;
        }
        switch (id) {
            case "AUTO_CRAFTING_TABLE" -> vanillaCraft(storage, blocks, level, key, state);
            case "AUTO_ARMOR_FORGE" -> shapedCraft(storage, blocks, key, state, "ARMOR_FORGE");
            case "AUTO_MAGIC_WORKBENCH" -> shapedCraft(storage, blocks, key, state, "MAGIC_WORKBENCH");
            case "AUTO_ENHANCED_CRAFTING_TABLE" -> shapedCraft(storage, blocks, key, state, "ENHANCED_CRAFTING_TABLE");
            case "AUTO_ANCIENT_ALTAR" -> shapedCraft(storage, blocks, key, state, "ANCIENT_ALTAR");
            case "AUTO_TABLE_SAW" -> tableSaw(storage, blocks, key, state);
            case "ADVANCED_CHARGING_BENCH" -> chargingBench(storage, blocks, key, state);
            case "ADVANCED_AUTO_DISENCHANTER" -> advancedDisenchant(storage, blocks, key, state);
            case "ELECTRIC_DUST_FABRICATOR" -> dustFabricator(storage, blocks, key, state, level);
            case "ELECTRIC_DUST_RECYCLER" -> dustRecycler(storage, blocks, key, state);
            default -> { }
        }
    }

    private static boolean usesToggle(String id) {
        return switch (id) {
            case "AUTO_CRAFTING_TABLE", "AUTO_ARMOR_FORGE", "AUTO_MAGIC_WORKBENCH",
                    "AUTO_ENHANCED_CRAFTING_TABLE", "AUTO_ANCIENT_ALTAR", "AUTO_TABLE_SAW" -> true;
            default -> false;
        };
    }

    /** Upstream AutoCrafter: exact positional 3x3 match and one item per grid slot. */
    private static void shapedCraft(SlimefunStorage storage, Map<String, String> blocks,
            String key, CompoundTag state, String recipeType) {
        for (SlimefunRecipes.GridRecipe recipe : SlimefunRecipes.gridRecipes(recipeType)) {
            boolean matches = true;
            for (int i = 0; i < 9; i++) {
                ItemStack slot = input(state, i);
                Ingredient want = recipe.grid()[i];
                if (want == null) {
                    if (!slot.isEmpty()) {
                        matches = false;
                        break;
                    }
                    continue;
                }
                if (slot.isEmpty() || !want.matchesIgnoreCount(slot)
                        || (slot.getCount() == 1 && slot.getMaxStackSize() != 1)) {
                    matches = false;
                    break;
                }
            }
            if (!matches) {
                continue;
            }
            ItemStack output = recipe.out().stack();
            if (!canPush(state, output) || !consumeEnergy(storage, blocks, key, 128)) {
                return;
            }
            for (int i = 0; i < 9; i++) {
                if (!input(state, i).isEmpty()) {
                    consumeInput(state, i, 1);
                }
            }
            pushOutput(state, output, 2);
            return;
        }
    }

    /** Upstream AutoCraftingTable: key item narrows recipes; empty positions are compressed away. */
    private static void vanillaCraft(SlimefunStorage storage, Map<String, String> blocks,
            ServerLevel level, String key, CompoundTag state) {
        String recipeKey = state.getStringOr("recipe_item", "");
        if (recipeKey.isEmpty()) {
            return;
        }
        net.minecraft.world.item.Item keyItem = BuiltInRegistries.ITEM.getValue(Identifier.parse(recipeKey));
        if (keyItem == null || keyItem == Items.AIR) {
            return;
        }
        List<ItemStack> compressed = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = input(state, i);
            if (!stack.isEmpty()) {
                if (stack.getCount() == 1 && stack.getMaxStackSize() != 1) {
                    return;
                }
                compressed.add(stack.copyWithCount(!stack.isEmpty() ? 1 : 0));
            }
        }
        if (compressed.isEmpty()) {
            return;
        }
        for (RecipeHolder<?> holder : level.getServer().getRecipeManager().getRecipes()) {
            if (!(holder.value() instanceof ShapedRecipe)
                    && !(holder.value() instanceof net.minecraft.world.item.crafting.ShapelessRecipe)) {
                continue;
            }
            net.minecraft.world.item.crafting.CraftingRecipe crafting =
                    (net.minecraft.world.item.crafting.CraftingRecipe) holder.value();
            ItemStack output = crafting.assemble(CraftingInput.EMPTY);
            if (output.isEmpty() || output.getItem() != keyItem || !canPush(state, output)) {
                continue;
            }
            List<net.minecraft.world.item.crafting.Ingredient> ingredients = new ArrayList<>();
            if (crafting instanceof ShapedRecipe shaped) {
                for (var optional : shaped.getIngredients()) {
                    optional.ifPresent(ingredients::add);
                }
            } else {
                ingredients.addAll(crafting.placementInfo().ingredients());
            }
            if (ingredients.isEmpty()) {
                continue;
            }
            boolean shapedMatch = ingredients.size() == compressed.size();
            if (shapedMatch) {
                for (int i = 0; i < ingredients.size(); i++) {
                    if (!ingredients.get(i).test(compressed.get(i))) {
                        shapedMatch = false;
                        break;
                    }
                }
            }
            boolean shapelessMatch = false;
            if (!shapedMatch && ingredients.size() == compressed.size()) {
                List<ItemStack> remaining = new ArrayList<>(compressed);
                shapelessMatch = true;
                for (net.minecraft.world.item.crafting.Ingredient ingredient : ingredients) {
                    boolean found = false;
                    for (int i = 0; i < remaining.size(); i++) {
                        if (ingredient.test(remaining.get(i))) {
                            remaining.remove(i);
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        shapelessMatch = false;
                        break;
                    }
                }
            }
            if ((!shapedMatch && !shapelessMatch) || !consumeEnergy(storage, blocks, key, 128)) {
                continue;
            }
            for (int i = 0; i < 9; i++) {
                if (!input(state, i).isEmpty()) {
                    consumeInput(state, i, 1);
                }
            }
            pushOutput(state, output.copy(), 2);
            return;
        }
    }

    /** Table Saw: log/wood/stem/hyphae to eight planks, planks to four sticks. */
    private static void tableSaw(SlimefunStorage storage, Map<String, String> blocks,
            String key, CompoundTag state) {
        ItemStack in = input(state, 0);
        if (in.isEmpty()) {
            return;
        }
        ItemStack out = ItemStack.EMPTY;
        Identifier name = BuiltInRegistries.ITEM.getKey(in.getItem());
        String path = name.getPath();
        if (path.endsWith("_log") || path.endsWith("_wood") || path.endsWith("_stem") || path.endsWith("_hyphae")) {
            String stripped = path.startsWith("stripped_") ? path.substring("stripped_".length()) : path;
            String planks = stripped.substring(0, stripped.lastIndexOf('_')) + "_planks";
            net.minecraft.world.item.Item plankItem = BuiltInRegistries.ITEM.getValue(
                    Identifier.withDefaultNamespace(planks));
            if (plankItem != null && plankItem != Items.AIR) {
                out = new ItemStack(plankItem, 8);
            }
        } else if (in.is(net.minecraft.tags.ItemTags.PLANKS)) {
            out = new ItemStack(Items.STICK, 4);
        }
        if (!out.isEmpty() && canPush(state, out) && consumeEnergy(storage, blocks, key, 128)) {
            consumeInput(state, 0, 1);
            pushOutput(state, out, 2);
        }
    }

    /** Advanced Charging Bench: charge one gadget per tick at 5 + 5*tier J. */
    private static void chargingBench(SlimefunStorage storage, Map<String, String> blocks,
            String key, CompoundTag state) {
        int tier = state.getIntOr("tier", 0);
        float amount = 5 + 5 * tier;
        int cost = 10 + 10 * tier;
        for (int slot = 0; slot < 2; slot++) {
            ItemStack item = input(state, slot);
            if (item.isEmpty()) {
                continue;
            }
            float capacity = FluffyMachinesPortableCharger.capacity(item);
            if (capacity <= 0) {
                moveInputToOutput(state, slot, 2);
                return;
            }
            if (com.slimefun.fabric.item.Gadgets.charge(item) >= capacity) {
                moveInputToOutput(state, slot, 2);
                return;
            }
            if (!consumeEnergy(storage, blocks, key, cost)) {
                return;
            }
            com.slimefun.fabric.item.Gadgets.setCharge(item,
                    com.slimefun.fabric.item.Gadgets.charge(item) + amount, capacity);
            writeInput(state, slot, item);
            return;
        }
    }

    /** Advanced Auto Disenchanter: 60 powered progress ticks, one selected enchant. */
    private static void advancedDisenchant(SlimefunStorage storage, Map<String, String> blocks,
            String key, CompoundTag state) {
        int selected = state.getIntOr("selected_enchant", -1);
        if (selected < 0 || !outputEmpty(state, 2)) {
            return;
        }
        ItemStack item = input(state, 0);
        ItemStack bookInput = input(state, 1);
        ItemEnchantments enchantments = item.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (item.isEmpty() || item.is(Items.BOOK) || item.is(Items.ENCHANTED_BOOK)
                || enchantments.isEmpty()
                || !"ANCIENT_BOOK".equals(SlimefunItems.idOf(bookInput))) {
            state.putInt("progress", 0);
            return;
        }
        List<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>> holders =
                new ArrayList<>(enchantments.keySet());
        if (selected >= holders.size()) {
            state.putInt("progress", 0);
            return;
        }
        if (state.getIntOr("progress", 0) < 60) {
            if (!consumeEnergy(storage, blocks, key, 1024)) {
                return;
            }
            state.putInt("progress", state.getIntOr("progress", 0) + 1);
            state.putInt("progress_max", 60);
            return;
        }

        var holder = holders.get(selected);
        ItemStack disenchanted = item.copy();
        disenchanted.setCount(1);
        var mutable = new ItemEnchantments.Mutable(enchantments);
        mutable.removeIf(h -> h == holder);
        disenchanted.set(DataComponents.ENCHANTMENTS, mutable.toImmutable());
        ItemStack enchantedBook = new ItemStack(Items.ENCHANTED_BOOK);
        var stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        stored.set(holder, enchantments.getLevel(holder));
        enchantedBook.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
        consumeInput(state, 0, 1);
        consumeInput(state, 1, 1);
        pushOutput(state, disenchanted, 2);
        pushOutput(state, enchantedBook, 2);
        state.putInt("progress", 0);
        state.putInt("selected_enchant", -1);
    }

    /** Cobblestone/andesite/diorite/granite -> one uniformly random washer dust. */
    private static void dustFabricator(SlimefunStorage storage, Map<String, String> blocks,
            String key, CompoundTag state, ServerLevel level) {
        for (int slot = 0; slot < 2; slot++) {
            ItemStack in = input(state, slot);
            if (!(in.is(Items.COBBLESTONE) || in.is(Items.ANDESITE) || in.is(Items.DIORITE) || in.is(Items.GRANITE))) {
                continue;
            }
            String dust = DUSTS[level.getRandom().nextInt(DUSTS.length)];
            ItemStack out = SlimefunItems.stack(dust);
            if (canPush(state, out) && consumeEnergy(storage, blocks, key, 256)) {
                consumeInput(state, slot, 1);
                pushOutput(state, out, 2);
            }
            return;
        }
    }

    /** Eight of any washer dust -> one sifted ore after two powered machine ticks. */
    private static void dustRecycler(SlimefunStorage storage, Map<String, String> blocks,
            String key, CompoundTag state) {
        ItemStack sifted = SlimefunItems.stack("SIFTED_ORE");
        if (!canPush(state, sifted)) {
            return;
        }
        for (int slot = 0; slot < 2; slot++) {
            ItemStack in = input(state, slot);
            String dust = SlimefunItems.idOf(in);
            if (in.getCount() < 8 || dust == null || !List.of(DUSTS).contains(dust)) {
                continue;
            }
            if (!consumeEnergy(storage, blocks, key, 32)) {
                return;
            }
            int progress = state.getIntOr("progress", 0) + 1;
            state.putInt("progress", progress);
            state.putInt("progress_max", 2);
            if (progress >= 2) {
                consumeInput(state, slot, 8);
                pushOutput(state, sifted, 2);
                state.putInt("progress", 0);
            }
            return;
        }
        state.putInt("progress", 0);
    }

    /** Water Sprinkler: water below, radius 2, 50% age growth and sugar-cane extension. */
    private static void sprinkler(SlimefunStorage storage, Map<String, String> blocks,
            ServerLevel level, String key, CompoundTag state) {
        BlockPos center = blockPos(key);
        if (!level.getBlockState(center.below()).is(Blocks.WATER)) {
            return;
        }
        boolean acted = false;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-2, 0, -2), center.offset(2, 0, 2))) {
            BlockState crop = level.getBlockState(pos);
            boolean grew = false;
            if (crop.is(Blocks.SUGAR_CANE)) {
                if (level.getRandom().nextDouble() < 0.5) {
                    for (int up = 1; up < 3; up++) {
                        BlockPos above = pos.above(up);
                        if (level.getBlockState(above).isAir()) {
                            level.setBlockAndUpdate(above, Blocks.SUGAR_CANE.defaultBlockState());
                            grew = true;
                            break;
                        }
                        if (!level.getBlockState(above).is(Blocks.SUGAR_CANE)) {
                            break;
                        }
                    }
                }
            } else {
                IntegerProperty property = ageProperty(crop);
                if (property != null) {
                    int age = crop.getValue(property);
                    int max = property.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(age);
                    if (age < max && level.getRandom().nextDouble() < 0.5) {
                        level.setBlockAndUpdate(pos, crop.setValue(property, age + 1));
                        grew = true;
                    }
                }
            }
            if (grew || hasAgeProperty(crop) || crop.is(Blocks.SUGAR_CANE)) {
                if (!consumeEnergy(storage, blocks, key, 16)) {
                    return;
                }
                acted = true;
            }
        }
        state.putBoolean("powered", acted);
    }

    private static boolean hasAgeProperty(BlockState state) {
        return ageProperty(state) != null;
    }

    private static IntegerProperty ageProperty(BlockState state) {
        for (var property : state.getProperties()) {
            if (property instanceof IntegerProperty integer && "age".equals(integer.getName())) {
                return integer;
            }
        }
        return null;
    }

    // ---------------- inventory state ----------------

    private static ItemStack input(CompoundTag state, int slot) {
        ListTag in = state.getListOrEmpty("in");
        return slot < in.size() ? decodeStack(in.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
    }

    static void writeInput(CompoundTag state, int slot, ItemStack stack) {
        ListTag in = state.getListOrEmpty("in");
        while (in.size() <= slot) {
            in.add(encodeStack(ItemStack.EMPTY));
        }
        in.set(slot, encodeStack(stack));
        state.put("in", in);
    }

    private static void writeOutput(CompoundTag state, int slot, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        while (out.size() <= slot) {
            out.add(encodeStack(ItemStack.EMPTY));
        }
        out.set(slot, encodeStack(stack));
        state.put("out", out);
    }

    private static void consumeInput(CompoundTag state, int slot, int amount) {
        ItemStack stack = input(state, slot);
        stack.shrink(amount);
        writeInput(state, slot, stack);
    }

    private static void moveInputToOutput(CompoundTag state, int slot, int outputSlots) {
        ItemStack stack = input(state, slot);
        if (!stack.isEmpty() && canPush(state, stack, outputSlots)) {
            writeInput(state, slot, ItemStack.EMPTY);
            pushOutput(state, stack, outputSlots);
        }
    }

    private static boolean outputEmpty(CompoundTag state, int outputSlots) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < outputSlots; i++) {
            if (i < out.size() && !decodeStack(out.getCompoundOrEmpty(i)).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static boolean canPush(CompoundTag state, ItemStack stack) {
        return canPush(state, stack, 2);
    }

    private static boolean canPush(CompoundTag state, ItemStack stack, int outputSlots) {
        CompoundTag copy = state.copy();
        copy.put("out", state.getListOrEmpty("out").copy());
        return pushOutput(copy, stack, outputSlots);
    }

    private static boolean pushOutput(CompoundTag state, ItemStack stack, int outputSlots) {
        ItemStack[] slots = new ItemStack[outputSlots];
        ListTag outTag = state.getListOrEmpty("out");
        for (int i = 0; i < outputSlots; i++) {
            slots[i] = i < outTag.size() ? decodeStack(outTag.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
        }
        ItemStack remaining = stack.copy();
        for (int i = 0; i < outputSlots && !remaining.isEmpty(); i++) {
            if (!slots[i].isEmpty() && ItemStack.isSameItemSameComponents(slots[i], remaining)
                    && slots[i].getCount() < slots[i].getMaxStackSize()) {
                int move = Math.min(remaining.getCount(), slots[i].getMaxStackSize() - slots[i].getCount());
                slots[i].grow(move);
                remaining.shrink(move);
            }
        }
        for (int i = 0; i < outputSlots && !remaining.isEmpty(); i++) {
            if (slots[i].isEmpty()) {
                int move = Math.min(remaining.getCount(), remaining.getMaxStackSize());
                slots[i] = remaining.copyWithCount(move);
                remaining.shrink(move);
            }
        }
        if (!remaining.isEmpty()) {
            return false;
        }
        ListTag written = new ListTag();
        for (ItemStack slot : slots) {
            written.add(encodeStack(slot));
        }
        state.put("out", written);
        return true;
    }

    private static boolean consumeEnergy(SlimefunStorage storage, Map<String, String> blocks,
            String key, int amount) {
        List<String> capacitors = FluffyMachinesMechanics.networkCapacitors(blocks, key);
        int pool = 0;
        for (String cap : capacitors) {
            pool += storage.charge(cap);
        }
        if (pool < amount) {
            return false;
        }
        int remaining = amount;
        for (String cap : capacitors) {
            int charge = storage.charge(cap);
            int used = Math.min(charge, remaining);
            if (used > 0) {
                storage.setCharge(cap, charge - used);
                remaining -= used;
            }
            if (remaining == 0) {
                return true;
            }
        }
        return true;
    }

    // ---------------- menu ----------------

    private static final class SpecialMenu extends AbstractContainerMenu {
        private final String key;
        private final Layout layout;

        private SpecialMenu(int sync, Inventory playerInventory, String key, String id, Layout layout) {
            super(MenuType.GENERIC_9x6, sync);
            this.key = key;
            this.layout = layout;
            SpecialContainer container = new SpecialContainer(key, id, layout, playerInventory.player);
            for (int i = 0; i < 54; i++) {
                int input = inputIndex(layout, i);
                int output = outputIndex(layout, i);
                if (input >= 0) {
                    addSlot(new Slot(container, i, 0, 0));
                } else if (output >= 0) {
                    addSlot(new OutputSlot(container, i, 0, 0));
                } else {
                    addSlot(new DecoSlot(container, i, 0, 0));
                }
            }
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(playerInventory, col + row * 9 + 9, 0, 0));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col, 0, 0));
            }
        }

        @Override
        public void clicked(int slotId, int button, ContainerInput type, Player player) {
            if (slotId >= 0 && slotId < 54 && player instanceof ServerPlayer serverPlayer) {
                SlimefunStorage storage = SlimefunStorage.get(serverPlayer.level().getServer());
                CompoundTag state = storage.machineState(key);
                if (slotId == layout.toggleSlot() && layout.toggleSlot() >= 0) {
                    state.putBoolean("enabled", !state.getBooleanOr("enabled", false));
                    storage.touchMachines();
                    sendAllDataToRemote();
                    return;
                }
                if (slotId == layout.selectionSlot() && layout.selectionSlot() >= 0) {
                    ItemStack item = input(state, 0);
                    int count = item.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).size();
                    int next = count == 0 ? -1 : (state.getIntOr("selected_enchant", -1) + 1) % count;
                    state.putInt("selected_enchant", next);
                    state.putInt("progress", 0);
                    storage.touchMachines();
                    sendAllDataToRemote();
                    return;
                }
            }
            super.clicked(slotId, button, type, player);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    private static int inputIndex(Layout layout, int menuSlot) {
        for (int i = 0; i < layout.inputMenu().length; i++) {
            if (layout.inputMenu()[i] == menuSlot) {
                return i;
            }
        }
        return -1;
    }

    private static int outputIndex(Layout layout, int menuSlot) {
        for (int i = 0; i < layout.outputMenu().length; i++) {
            if (layout.outputMenu()[i] == menuSlot) {
                return i;
            }
        }
        return -1;
    }

    private static final class DecoSlot extends Slot {
        DecoSlot(Container container, int slot, int x, int y) { super(container, slot, x, y); }
        @Override public boolean mayPickup(Player player) { return false; }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
    }

    private static final class OutputSlot extends Slot {
        OutputSlot(Container container, int slot, int x, int y) { super(container, slot, x, y); }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
    }

    private static final class SpecialContainer implements Container {
        private final String key;
        private final String id;
        private final Layout layout;
        private final SlimefunStorage storage;
        private final SimpleContainer deco = new SimpleContainer(1);

        private SpecialContainer(String key, String id, Layout layout, Player player) {
            this.key = key;
            this.id = id;
            this.layout = layout;
            this.storage = SlimefunStorage.get(player.level().getServer());
            deco.setItem(0, new ItemStack(Items.STAINED_GLASS_PANE.gray()));
        }

        private CompoundTag state() {
            return storage.machineState(key);
        }

        @Override public int getContainerSize() { return 54; }
        @Override public boolean isEmpty() { return false; }

        @Override
        public ItemStack getItem(int slot) {
            int inputIndex = inputIndex(layout, slot);
            if (inputIndex >= 0) {
                return input(state(), inputIndex);
            }
            int outputIndex = outputIndex(layout, slot);
            if (outputIndex >= 0) {
                ListTag out = state().getListOrEmpty("out");
                return outputIndex < out.size() ? decodeStack(out.getCompoundOrEmpty(outputIndex)) : ItemStack.EMPTY;
            }
            if (slot == layout.toggleSlot()) {
                boolean enabled = state().getBooleanOr("enabled", false);
                ItemStack icon = new ItemStack(enabled ? Items.REDSTONE : Items.GUNPOWDER);
                icon.set(DataComponents.CUSTOM_NAME, Component.literal("Enabled: " + (enabled ? "✔" : "✘")));
                return icon;
            }
            if (slot == layout.keySlot()) {
                String itemKey = state().getStringOr("recipe_item", "");
                net.minecraft.world.item.Item item = itemKey.isEmpty() ? Items.BARRIER
                        : BuiltInRegistries.ITEM.getValue(Identifier.parse(itemKey));
                ItemStack icon = new ItemStack(item == null ? Items.BARRIER : item);
                if (item == null || item == Items.BARRIER) {
                    icon.set(DataComponents.CUSTOM_NAME, Component.literal("No Recipe"));
                }
                return icon;
            }
            if (slot == layout.selectionSlot()) {
                int selected = state().getIntOr("selected_enchant", -1);
                ItemStack icon = new ItemStack(selected >= 0 ? Items.ENCHANTED_BOOK : Items.BOOK);
                icon.set(DataComponents.CUSTOM_NAME, Component.literal(selected >= 0
                        ? "Selected enchantment " + (selected + 1) : "No enchantment selected"));
                return icon;
            }
            if (slot == layout.progressSlot()) {
                ItemStack icon = new ItemStack(Items.CLOCK);
                icon.set(DataComponents.CUSTOM_NAME, Component.literal("Progress: "
                        + state().getIntOr("progress", 0) + "/" + Math.max(1, state().getIntOr("progress_max", 1))));
                return icon;
            }
            return deco.getItem(0);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack current = getItem(slot);
            if (current.isEmpty() || (inputIndex(layout, slot) < 0 && outputIndex(layout, slot) < 0)) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = current.split(amount);
            setItem(slot, current);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = getItem(slot);
            if (inputIndex(layout, slot) >= 0 || outputIndex(layout, slot) >= 0) {
                setItem(slot, ItemStack.EMPTY);
            }
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            int inputIndex = inputIndex(layout, slot);
            if (inputIndex >= 0) {
                writeInput(state(), inputIndex, stack);
                storage.touchMachines();
                return;
            }
            int outputIndex = outputIndex(layout, slot);
            if (outputIndex >= 0) {
                writeOutput(state(), outputIndex, stack);
                storage.touchMachines();
            }
        }

        @Override public void setChanged() { storage.touchMachines(); }
        @Override public boolean stillValid(Player player) { return true; }
        @Override public void clearContent() {}
    }

    // ---------------- positions ----------------

    private static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().identifier().toString()
                + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static BlockPos blockPos(String key) {
        String[] parts = key.substring(key.indexOf(';') + 1).split(";");
        return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.substring(0, key.indexOf(';'));
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().toString().equals(dim)) {
                return level;
            }
        }
        return null;
    }
}
