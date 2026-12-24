package com.slimefun.fabric.electric;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.crafting.SlimefunRecipes;

/**
 * Slimefun4 auto crafters: a skull block sitting on top of a storage block
 * (chest, trapped chest, barrel, shulker box or {@code CRAFTER_SMART_PORT}).
 * Sneak-click selects a recipe from the item in hand (vanilla recipes for
 * VANILLA_AUTO_CRAFTER, the slimefun item's own recipe for the others);
 * click shows the stored recipe with an enable/delete toggle. Each machine
 * tick crafts once from the inventory below.
 */
public final class AutoCrafters {

    private AutoCrafters() { }

    private static final java.util.Set<String> CRAFTER_IDS = java.util.Set.of(
            "VANILLA_AUTO_CRAFTER", "ENHANCED_AUTO_CRAFTER", "ARMOR_AUTO_CRAFTER",
            // FluffyMachines/Supreme variants — same auto-crafter mechanic upstream
            // (fluffy AutoCrafter family; supreme ElectricCrafter tiers), differing only
            // in energy/speed stats which live in machineConfig.
            "AUTO_CRAFTING_TABLE", "AUTO_ENHANCED_CRAFTING_TABLE", "AUTO_MAGIC_WORKBENCH",
            "AUTO_ARMOR_FORGE", "AUTO_TABLE_SAW",
            "SUPREME_ELECTRIC_CRAFTER_I", "SUPREME_ELECTRIC_CRAFTER_II", "SUPREME_ELECTRIC_CRAFTER_III",
            // DynaTech kitchen auto crafter — same SlimefunAutoCrafter mechanic upstream,
            // bound to the ExoticGarden KITCHEN recipe type.
            "DYNATECH_KITCHEN_AUTO_CRAFTER");

    /** The slimefun recipe type a crafter id uses (null = vanilla recipes). */
    static String recipeTypeOf(String sfId) {
        return switch (sfId) {
            case "ENHANCED_AUTO_CRAFTER", "AUTO_ENHANCED_CRAFTING_TABLE",
                    "SUPREME_ELECTRIC_CRAFTER_I", "SUPREME_ELECTRIC_CRAFTER_II",
                    "SUPREME_ELECTRIC_CRAFTER_III" -> "ENHANCED_CRAFTING_TABLE";
            case "ARMOR_AUTO_CRAFTER", "AUTO_ARMOR_FORGE" -> "ARMOR_FORGE";
            case "AUTO_MAGIC_WORKBENCH" -> "MAGIC_WORKBENCH";
            case "AUTO_TABLE_SAW" -> "TABLE_SAW";
            case "DYNATECH_KITCHEN_AUTO_CRAFTER" -> "KITCHEN";
            default -> null;
        };
    }

    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (id == null || !CRAFTER_IDS.contains(id)) {
                return InteractionResult.PASS;
            }
            String key = posKey(level, hit.getBlockPos());
            if (player.isShiftKeyDown()) {
                selectRecipe(player, key, hit.getBlockPos(), id);
            } else {
                showRecipe(player, key, id);
            }
            return InteractionResult.FAIL;
        });
        // CrafterSmartPort: a 36-input / 12-output storage interface for the
        // auto crafters (CrafterSmartPortParser port).
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            if ("CRAFTER_SMART_PORT".equals(SlimefunBlocks.idAt(level, hit.getBlockPos()))) {
                SmartPortMenu.open(player, posKey(level, hit.getBlockPos()));
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
    }

    /**
     * Assembler UI: the machine slots plus an enable toggle (default off,
     * SF4 KEY_ENABLED=false) and spawn-height adjusters (default 3.0).
     */
    public static void openAssemblerMenu(Player player, String posKey, String title) {
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        CompoundTag state = st.machineState(posKey);
        boolean enabled = state.getBooleanOr("enabled", false);
        double offset = state.getDoubleOr("offset", 3.0);

        ItemStack toggle = new ItemStack(enabled ? Items.DYE.lime() : Items.DYE.gray());
        toggle.set(DataComponents.CUSTOM_NAME,
                Component.literal(enabled ? "Enabled — click to disable" : "Disabled — click to enable"));
        ItemStack up = new ItemStack(Items.ARROW);
        up.set(DataComponents.CUSTOM_NAME,
                Component.literal("Spawn height: " + offset + " — click +0.1"));
        ItemStack down = new ItemStack(Items.ARROW);
        down.set(DataComponents.CUSTOM_NAME, Component.literal("Spawn height -0.1"));

        // SF4 AbstractEntityAssembler menu borders: head-icon border around the
        // head slots, body-icon border around the body slots, gray elsewhere.
        boolean wither = title.contains("Wither");
        ItemStack headIcon = new ItemStack(
                wither ? Items.WITHER_SKELETON_SKULL : Items.CARVED_PUMPKIN);
        headIcon.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
        ItemStack bodyIcon = new ItemStack(wither ? Items.SOUL_SAND : Items.IRON_BLOCK);
        bodyIcon.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
        ItemStack gray = new ItemStack(Items.STAINED_GLASS_PANE.gray());
        gray.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
        java.util.Map<Integer, ItemStack> icons = new java.util.HashMap<>();
        icons.put(4, toggle);
        icons.put(8, up);
        icons.put(17, down);
        for (int s : new int[] {9, 10, 11, 18, 20, 27, 29, 36, 37, 38}) {
            icons.putIfAbsent(s, headIcon);
        }
        for (int s : new int[] {15, 16, 17, 24, 26, 33, 35, 42, 43, 44}) {
            icons.putIfAbsent(s, bodyIcon);
        }
        for (int s : new int[] {0, 2, 3, 5, 6, 12, 14, 21, 23, 30, 32, 39, 40, 41}) {
            icons.putIfAbsent(s, gray);
        }
        MachineMenu.open(player, posKey, title, icons, (slot, button, type, sp, key) -> {
            SlimefunStorage storage = SlimefunStorage.get(sp.level().getServer());
            CompoundTag s = storage.machineState(key);
            if (slot == 4) {
                s.putBoolean("enabled", !s.getBooleanOr("enabled", false));
            } else if (slot == 8) {
                s.putDouble("offset", Math.round((s.getDoubleOr("offset", 3.0) + 0.1) * 10) / 10.0);
            } else if (slot == 17) {
                s.putDouble("offset", Math.round((s.getDoubleOr("offset", 3.0) - 0.1) * 10) / 10.0);
            } else {
                return false;
            }
            storage.touchMachines();
            openAssemblerMenu(sp, key, title);
            return true;
        });
    }

    static String posKey(net.minecraft.world.level.Level level, BlockPos pos) {
        return level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    // ---------------- recipe resolution ----------------

    /** A resolved recipe: one predicate + display icon per ingredient slot + the result. */
    record CrafterRecipe(List<java.util.function.Predicate<ItemStack>> ingredients,
            List<ItemStack> icons, ItemStack result) { }

    /** Resolve the stored recipe for the crafter block. Null when unset/unresolvable. */
    // recipe resolution is per-tick otherwise: the vanilla path alone does a
    // registry lookup + predicate rebuild + dummy assemble every slimefun tick
    // per crafter — the dominant machine-tick cost on a live server (/sf timings)
    private static final java.util.Map<String, CrafterRecipe> RESOLVE_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<String> RESOLVE_NULLS =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    static CrafterRecipe resolve(SlimefunStorage st, ServerLevel level, CompoundTag state,
            String sfId) {
        String stored = state.getStringOr("recipe", "");
        if (stored.isEmpty()) {
            return null;
        }
        String cacheKey = stored + "|" + sfId;
        CrafterRecipe cached = RESOLVE_CACHE.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        if (RESOLVE_NULLS.contains(cacheKey)) {
            return null;
        }
        CrafterRecipe resolved;
        if (stored.startsWith("v:")) {
            resolved = resolveVanilla(level, stored.substring(2));
        } else if (stored.startsWith("sf:")) {
            resolved = resolveSlimefun(stored.substring(3), recipeTypeOf(sfId));
        } else {
            resolved = null;
        }
        if (resolved != null) {
            RESOLVE_CACHE.put(cacheKey, resolved);
        } else {
            RESOLVE_NULLS.add(cacheKey);
        }
        return resolved;
    }

    private static CrafterRecipe resolveVanilla(ServerLevel level, String key) {
        try {
            ResourceKey<Recipe<?>> rk = ResourceKey.create(
                    net.minecraft.core.registries.Registries.RECIPE, Identifier.parse(key));
            Optional<RecipeHolder<?>> holder = level.getServer().getRecipeManager().byKey(rk);
            if (holder.isEmpty() || !(holder.get().value() instanceof CraftingRecipe recipe)) {
                return null;
            }
            List<java.util.function.Predicate<ItemStack>> preds = new ArrayList<>();
            List<ItemStack> icons = new ArrayList<>();
            for (Ingredient ing : recipe.placementInfo().ingredients()) {
                if (ing != null && !ing.isEmpty()) {
                    preds.add(ing::test);
                    icons.add(ing.items().findFirst()
                            .map(h -> new ItemStack(h.value())).orElse(ItemStack.EMPTY));
                }
            }
            ItemStack result = recipe.assemble(CraftingInput.EMPTY);
            if (result.isEmpty() || preds.isEmpty()) {
                return null;
            }
            return new CrafterRecipe(preds, icons, result);
        } catch (Exception e) {
            return null;
        }
    }

    private static CrafterRecipe resolveSlimefun(String sfId, String type) {
        if (type == null) {
            return null;
        }
        for (SlimefunRecipes.GridRecipe r : SlimefunRecipes.gridRecipes(type)) {
            if (r.out() != null && sfId.equals(r.out().sfId())) {
                List<java.util.function.Predicate<ItemStack>> preds = new ArrayList<>();
                List<ItemStack> icons = new ArrayList<>();
                for (com.slimefun.fabric.crafting.Ingredient g : r.grid()) {
                    if (g != null) {
                        preds.add(g::matchesIgnoreCount);
                        icons.add(g.stack());
                    }
                }
                ItemStack result = r.out().stack();
                if (preds.isEmpty() || result.isEmpty()) {
                    return null;
                }
                return new CrafterRecipe(preds, icons, result);
            }
        }
        return null;
    }

    // ---------------- machine tick ----------------

    /**
     * One auto-crafter tick — crafts once from the inventory below. Returns
     * true when a craft happened (energy is drawn).
     */
    /** @internal exposed for game tests */
    public static boolean tick(SlimefunStorage st, ServerLevel level, String posKey, String sfId,
            CompoundTag state) {
        if (state.getBooleanOr("recipe_disabled", false)) {
            return false;
        }
        CrafterRecipe recipe = resolve(st, level, state, sfId);
        if (recipe == null) {
            return false;
        }
        Container inv = storageBelow(st, level, Electric.blockPos(posKey));
        if (inv == null) {
            return false;
        }
        if (inv instanceof PortContainer port) {
            // CrafterInteractorManager.setIngredientCount equivalent
            st.machineState(port.key).putInt("ingredient_count", recipe.ingredients().size());
            st.touchMachines();
        }
        return craft(inv, recipe, state);
    }

    /**
     * The block below the crafter: a supported storage block entity, or a
     * CrafterSmartPort whose items live in machineState lists.
     */
    static Container storageBelow(SlimefunStorage st, ServerLevel level, BlockPos crafterPos) {
        BlockPos below = crafterPos.below();
        String id = SlimefunBlocks.idAt(level, below);
        if ("CRAFTER_SMART_PORT".equals(id)) {
            return new PortContainer(st, posKey(level, below));
        }
        // SlimefunTag.AUTO_CRAFTER_SUPPORTED_STORAGE_BLOCKS: shulker boxes,
        // chest, trapped_chest, barrel.
        var belowState = level.getBlockState(below);
        String key = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(belowState.getBlock()).getPath();
        boolean supported = belowState.getBlock()
                instanceof net.minecraft.world.level.block.ShulkerBoxBlock
                || key.equals("chest") || key.equals("trapped_chest") || key.equals("barrel");
        if (!supported) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(below);
        return be instanceof Container c ? c : null;
    }

    /** SF4 AbstractAutoCrafter.craft — predicate match, consume, add result + leftovers. */
    private static boolean craft(Container inv, CrafterRecipe recipe, CompoundTag state) {
        if (!fits(inv, recipe.result())) {
            return false;
        }
        // match each ingredient predicate against slot contents (1 unit each)
        java.util.Map<Integer, Integer> quantities = new java.util.HashMap<>();
        for (var pred : recipe.ingredients()) {
            boolean matched = false;
            for (int s = 0; s < inv.getContainerSize() && !matched; s++) {
                ItemStack cur = inv.getItem(s);
                if (!cur.isEmpty()
                        && quantities.getOrDefault(s, cur.getCount()) > 0
                        && pred.test(cur)) {
                    quantities.merge(s, cur.getCount() - 1, (a, b) -> a - 1);
                    matched = true;
                }
            }
            if (!matched) {
                return false;
            }
        }
        // consume
        List<ItemStack> leftovers = new ArrayList<>();
        for (var e : quantities.entrySet()) {
            ItemStack cur = inv.getItem(e.getKey());
            var tmpl = cur.getItem().getCraftingRemainder(cur);
            ItemStack leftover = tmpl == null ? ItemStack.EMPTY : tmpl.create();
            if (!leftover.isEmpty()) {
                ItemStack l = leftover.copy();
                l.setCount(e.getValue());
                leftovers.add(l);
            }
            inv.setItem(e.getKey(), e.getValue() <= 0 ? ItemStack.EMPTY
                    : cur.copyWithCount(e.getValue()));
        }
        insert(inv, recipe.result().copy());
        for (ItemStack l : leftovers) {
            insert(inv, l);
        }
        inv.setChanged();
        return true;
    }

    private static boolean fits(Container inv, ItemStack result) {
        for (int s = 0; s < inv.getContainerSize(); s++) {
            ItemStack cur = inv.getItem(s);
            if (cur.isEmpty()
                    || (ItemStack.isSameItemSameComponents(cur, result)
                            && cur.getCount() + result.getCount() <= result.getMaxStackSize())) {
                return true;
            }
        }
        return false;
    }

    private static void insert(Container inv, ItemStack stack) {
        for (int s = 0; s < inv.getContainerSize() && !stack.isEmpty(); s++) {
            ItemStack cur = inv.getItem(s);
            if (cur.isEmpty()) {
                inv.setItem(s, stack.copy());
                stack.setCount(0);
            } else if (ItemStack.isSameItemSameComponents(cur, stack)
                    && cur.getCount() < cur.getMaxStackSize()) {
                int move = Math.min(stack.getCount(), cur.getMaxStackSize() - cur.getCount());
                cur.grow(move);
                stack.shrink(move);
                inv.setItem(s, cur);
            }
        }
    }

    // ---------------- interactions ----------------

    private static void selectRecipe(Player player, String posKey, BlockPos pos, String sfId) {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            sp.sendSystemMessage(Component.literal("Hold the item you want to craft"));
            return;
        }
        SlimefunStorage st = SlimefunStorage.get(sp.level().getServer());
        CompoundTag state = st.machineState(posKey);

        String type = recipeTypeOf(sfId);
        if (type == null) {
            // VanillaAutoCrafter: list every vanilla recipe producing the held item
            List<RecipeHolder<?>> found = new ArrayList<>();
            for (RecipeHolder<?> h : sp.level().getServer().getRecipeManager().getRecipes()) {
                if (h.value() instanceof CraftingRecipe cr) {
                    try {
                        if (ItemStack.isSameItemSameComponents(
                                cr.assemble(CraftingInput.EMPTY), held)) {
                            found.add(h);
                        }
                    } catch (Exception ignored) { }
                }
            }
            if (found.isEmpty()) {
                sp.sendSystemMessage(Component.literal("No vanilla recipes produce this item"));
                return;
            }
            RecipePickerMenu.open(sp, posKey, sfId, found, 0);
        } else {
            // SlimefunAutoCrafter: the held slimefun item's own recipe
            String heldId = SlimefunItems.idOf(held);
            if (heldId == null || resolveSlimefun(heldId, type) == null) {
                sp.sendSystemMessage(Component.literal(
                        "Hold a slimefun item craftable in " + type));
                return;
            }
            state.putString("recipe", "sf:" + heldId);
            state.remove("recipe_disabled");
            st.touchMachines();
            showRecipe(sp, posKey, sfId);
        }
    }

    private static void showRecipe(Player player, String posKey, String sfId) {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        SlimefunStorage st = SlimefunStorage.get(sp.level().getServer());
        CompoundTag state = st.machineState(posKey);
        CrafterRecipe recipe = resolve(st, sp.level(), state, sfId);
        if (recipe == null) {
            sp.sendSystemMessage(Component.literal(
                    "No recipe selected — sneak-click with the item to craft"));
            return;
        }
        RecipeViewMenu.open(sp, posKey, sfId, recipe, state.getBooleanOr("recipe_disabled", false));
    }

    // ---------------- smart port storage ----------------

    /**
     * Container backed by the CRAFTER_SMART_PORT machineState: the 36 input
     * grid slots come first, then the 12 output slots. Crafters read inputs
     * and write outputs here.
     */
    public static final class PortContainer extends SimpleContainer
            implements net.minecraft.world.WorldlyContainer {
        private final SlimefunStorage st;
        private final String key;

        private static final int[] IN_SLOTS = new int[36];
        private static final int[] OUT_SLOTS = new int[12];
        static {
            for (int i = 0; i < 36; i++) IN_SLOTS[i] = i;
            for (int i = 0; i < 12; i++) OUT_SLOTS[i] = 36 + i;
        }

        public PortContainer(SlimefunStorage st, String key) {
            super(48);
            this.st = st;
            this.key = key;
            load();
        }

        private void load() {
            CompoundTag state = st.machineState(key);
            ListTag in = state.getListOrEmpty("pin");
            ListTag out = state.getListOrEmpty("pout");
            for (int i = 0; i < 36; i++) {
                if (i < in.size()) {
                    setItem(i, Electric.decodeStack(in.getCompoundOrEmpty(i)));
                }
            }
            for (int i = 0; i < 12; i++) {
                if (i < out.size()) {
                    setItem(36 + i, Electric.decodeStack(out.getCompoundOrEmpty(i)));
                }
            }
        }

        @Override
        public void setChanged() {
            CompoundTag state = st.machineState(key);
            ListTag in = new ListTag();
            for (int i = 0; i < 36; i++) {
                in.add(Electric.encodeStack(getItem(i)));
            }
            ListTag out = new ListTag();
            for (int i = 0; i < 12; i++) {
                out.add(Electric.encodeStack(getItem(36 + i)));
            }
            state.put("pin", in);
            state.put("pout", out);
            st.touchMachines();
        }

        // Item transport (hoppers/cargo): inserts go to inputs, extracts from outputs.
        @Override
        public int[] getSlotsForFace(net.minecraft.core.Direction side) {
            return side == net.minecraft.core.Direction.DOWN ? OUT_SLOTS : IN_SLOTS;
        }

        @Override
        public boolean canPlaceItemThroughFace(int slot, ItemStack stack,
                net.minecraft.core.Direction dir) {
            return slot < 36;
        }

        @Override
        public boolean canTakeItemThroughFace(int slot, ItemStack stack,
                net.minecraft.core.Direction dir) {
            return slot >= 36;
        }
    }

    // ---------------- menus ----------------

    /** Paginated list of vanilla recipes producing the held item (SF4 updateRecipe). */
    private static final class RecipePickerMenu extends AbstractContainerMenu {
        private final String posKey;
        private final String sfId;
        private final List<RecipeHolder<?>> recipes;
        private final int page;

        private RecipePickerMenu(int syncId, Inventory inv, SimpleContainer c, String posKey,
                String sfId, List<RecipeHolder<?>> recipes, int page) {
            super(MenuType.GENERIC_9x6, syncId);
            this.posKey = posKey;
            this.sfId = sfId;
            this.recipes = recipes;
            this.page = page;
            for (int i = 0; i < 54; i++) {
                addSlot(new DecoSlot(c, i, 0, 0));
            }
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(inv, col + row * 9 + 9, 0, 0));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col, 0, 0));
            }
        }

        static void open(ServerPlayer p, String posKey, String sfId,
                List<RecipeHolder<?>> recipes, int page) {
            SimpleContainer c = new SimpleContainer(54);
            RecipeHolder<?> h = recipes.get(page);
            if (h.value() instanceof CraftingRecipe cr) {
                int slot = 10;
                for (Ingredient ing : cr.placementInfo().ingredients()) {
                    if (slot > 43) break;
                    if (ing != null && !ing.isEmpty()) {
                        ItemStack display = ing.items().findFirst()
                                .map(hh -> new ItemStack(hh.value())).orElse(ItemStack.EMPTY);
                        c.setItem(slot, display);
                    }
                    if (slot % 9 == 6) slot += 3; else slot++;
                }
                try {
                    c.setItem(24, cr.assemble(CraftingInput.EMPTY));
                } catch (Exception ignored) { }
            }
            navItem(c, 46, "< Prev  (" + (page + 1) + "/" + recipes.size() + ")");
            navItem(c, 52, "Next >  (" + (page + 1) + "/" + recipes.size() + ")");
            ItemStack select = new ItemStack(Items.DYE.lime());
            select.set(DataComponents.CUSTOM_NAME, Component.literal("Select this recipe"));
            c.setItem(49, select);
            p.openMenu(new SimpleMenuProvider(
                    (syncId, inv, pl) -> new RecipePickerMenu(syncId, inv, c, posKey, sfId,
                            recipes, page),
                    com.slimefun.fabric.ComputerGui.windowTitle("Choose recipe", "crafter")));
        }

        private static void navItem(SimpleContainer c, int slot, String name) {
            ItemStack i = new ItemStack(Items.ARROW);
            i.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            c.setItem(slot, i);
        }

        @Override
        public void clicked(int slotId, int button, ContainerInput type, Player player) {
            if (!(player instanceof ServerPlayer sp)) {
                super.clicked(slotId, button, type, player);
                return;
            }
            if (slotId == 46 && page > 0) {
                open(sp, posKey, sfId, recipes, page - 1);
            } else if (slotId == 52 && page < recipes.size() - 1) {
                open(sp, posKey, sfId, recipes, page + 1);
            } else if (slotId == 49) {
                RecipeHolder<?> h = recipes.get(page);
                SlimefunStorage st = SlimefunStorage.get(sp.level().getServer());
                CompoundTag st8 = st.machineState(posKey);
                st8.putString("recipe", "v:" + h.id().identifier());
                st8.remove("recipe_disabled");
                st.touchMachines();
                showRecipe(sp, posKey, sfId);
            } else if (slotId >= 0 && slotId < 54) {
                this.sendAllDataToRemote();
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

        @Override
        public boolean stillValid(Player player) { return true; }
    }

    /** Recipe preview with enable/disable + delete (SF4 showRecipe). */
    private static final class RecipeViewMenu extends AbstractContainerMenu {
        private final String posKey;
        private final String sfId;

        private RecipeViewMenu(int syncId, Inventory inv, SimpleContainer c, String posKey,
                String sfId) {
            super(MenuType.GENERIC_9x6, syncId);
            this.posKey = posKey;
            this.sfId = sfId;
            for (int i = 0; i < 54; i++) {
                addSlot(new DecoSlot(c, i, 0, 0));
            }
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(inv, col + row * 9 + 9, 0, 0));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col, 0, 0));
            }
        }

        static void open(ServerPlayer p, String posKey, String sfId, CrafterRecipe recipe,
                boolean disabled) {
            SimpleContainer c = new SimpleContainer(54);
            // ingredients shown as a 3x3 crafting grid (slots 19-21/28-30/37-39)
            int[] grid = {19, 20, 21, 28, 29, 30, 37, 38, 39};
            for (int i = 0; i < recipe.icons().size() && i < grid.length; i++) {
                ItemStack icon = recipe.icons().get(i);
                if (!icon.isEmpty()) {
                    c.setItem(grid[i], icon.copyWithCount(1));
                }
            }
            c.setItem(24, recipe.result());
            ItemStack toggle = new ItemStack(disabled ? Items.DYE.gray() : Items.BARRIER);
            toggle.set(DataComponents.CUSTOM_NAME, Component.literal(
                    disabled ? "Recipe disabled — click to enable"
                            : "Recipe enabled — click to disable, right-click to delete"));
            c.setItem(49, toggle);
            p.openMenu(new SimpleMenuProvider(
                    (syncId, inv, pl) -> new RecipeViewMenu(syncId, inv, c, posKey, sfId),
                    com.slimefun.fabric.ComputerGui.windowTitle("Auto Crafter", "crafter")));
        }

        @Override
        public void clicked(int slotId, int button, ContainerInput type, Player player) {
            if (!(player instanceof ServerPlayer sp)) {
                super.clicked(slotId, button, type, player);
                return;
            }
            if (slotId != 49) {
                if (slotId >= 0 && slotId < 54) {
                    this.sendAllDataToRemote();
                    return;
                }
                super.clicked(slotId, button, type, player);
                return;
            }
            SlimefunStorage st = SlimefunStorage.get(sp.level().getServer());
            CompoundTag state = st.machineState(posKey);
            if (button == 1) {
                // right click: delete recipe
                state.remove("recipe");
                state.remove("recipe_disabled");
                st.touchMachines();
                sp.closeContainer();
                sp.sendSystemMessage(Component.literal("Recipe removed"));
            } else {
                state.putBoolean("recipe_disabled",
                        !state.getBooleanOr("recipe_disabled", false));
                st.touchMachines();
                CrafterRecipe recipe = resolve(st, sp.level(), state, sfId);
                if (recipe != null) {
                    open(sp, posKey, sfId, recipe,
                            state.getBooleanOr("recipe_disabled", false));
                } else {
                    sp.closeContainer();
                }
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

        @Override
        public boolean stillValid(Player player) { return true; }
    }

    private static final class DecoSlot extends Slot {
        DecoSlot(Container c, int slot, int x, int y) {
            super(c, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player player) { return false; }

        @Override
        public boolean mayPlace(ItemStack stack) { return false; }
    }
}
