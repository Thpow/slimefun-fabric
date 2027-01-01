package com.slimefun.fabric.crafting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.Addons;
import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Slimefun multiblock machines. Structures are read from
 * {@code machines.json} (extracted from Slimefun4); detection follows
 * {@code MultiBlockListener}: the 3x3 slice is centered on
 * {@code clicked.relative(trigger)}, columns 0/2 sit at the same
 * horizontal offset in opposite directions, tried on N/E (symmetric) or
 * all four orientations.
 */
public final class Machines {

    public enum Mode {
        GRID, // positional 3x3 matching (crafting tables)
        UNORDERED, // multiset matching (smelteries)
        SINGLE, // first slot matching a 1-item recipe (grinders)
        SPECIAL
    }

    /** Slimefun's MultiBlock.SUPPORTED_TAGS + the FLINT_AND_STEEL->FIRE conversion. */
    private static final TagKey<Block>[] SUPPORTED_TAGS = new TagKey[] {
        BlockTags.LOGS, BlockTags.WOODEN_TRAPDOORS, BlockTags.WOODEN_SLABS,
        BlockTags.WOODEN_FENCES, BlockTags.FIRE
    };

    public record MachineDef(String name, String[] grid, String trigger, Mode mode, String recipeType) {

        public boolean isSymmetric() {
            return eq(grid[0], grid[2]) && eq(grid[3], grid[5]) && eq(grid[6], grid[8]);
        }

        private static boolean eq(String a, String b) {
            return a == null ? b == null : a.equals(b);
        }

        /** Center of the 3x3 slice, relative to the clicked block. */
        public BlockPos center(BlockPos clicked) {
            return switch (trigger) {
                case "UP" -> clicked.above();
                case "DOWN" -> clicked.below();
                default -> clicked;
            };
        }
    }

    private static final List<MachineDef> MACHINES = new ArrayList<>();
    private static final Direction[] KITCHEN_FURNACE_ORDER = {
            Direction.EAST, Direction.WEST, Direction.NORTH, Direction.SOUTH
    };
    private static final List<KitchenSound> KITCHEN_SOUNDS = new ArrayList<>();

    private record KitchenSound(Level level, BlockPos pos, SoundEvent sound, float volume, int tick) {}

    private static final Map<String, String[]> MODES = Map.ofEntries(
            Map.entry("EnhancedCraftingTable", new String[] {"GRID", "ENHANCED_CRAFTING_TABLE"}),
            Map.entry("ArmorForge", new String[] {"GRID", "ARMOR_FORGE"}),
            Map.entry("MagicWorkbench", new String[] {"GRID", "MAGIC_WORKBENCH"}),
            Map.entry("Smeltery", new String[] {"UNORDERED", "SMELTERY"}),
            Map.entry("MakeshiftSmeltery", new String[] {"UNORDERED", "MAKESHIFT_SMELTERY"}),
            Map.entry("GrindStone", new String[] {"SINGLE", "GRIND_STONE"}),
            Map.entry("OreCrusher", new String[] {"SINGLE", "ORE_CRUSHER"}),
            Map.entry("Compressor", new String[] {"SINGLE", "COMPRESSOR"}),
            Map.entry("PressureChamber", new String[] {"SINGLE", "PRESSURE_CHAMBER"}),
            Map.entry("Juicer", new String[] {"SINGLE", "JUICER"}),
            Map.entry("OreWasher", new String[] {"SPECIAL", "ORE_WASHER"}),
            Map.entry("AutomatedPanningMachine", new String[] {"SPECIAL", "AUTOMATED_PANNING_MACHINE"}),
            Map.entry("TableSaw", new String[] {"SPECIAL", "TABLE_SAW"}),
            Map.entry("IndustrialMiner", new String[] {"SPECIAL", "INDUSTRIAL_MINER"}),
            Map.entry("AdvancedIndustrialMiner", new String[] {"SPECIAL", "INDUSTRIAL_MINER"}),
            // TranscEndence Nanobot Crafter: dispenser-grid crafting table multiblock
            Map.entry("NanobotCrafter", new String[] {"GRID", "NANOBOT_CRAFTER"}),
            Map.entry("Kitchen", new String[] {"GRID", "KITCHEN"}),
            Map.entry("ElementForge", new String[] {"GRID", "ELEMENT_FORGE"}),
            Map.entry("AlchemicStation", new String[] {"GRID", "ALCHEMIC_STATION"}),
            Map.entry("WitherGolem", new String[] {"SPECIAL", "WITHER_GOLEM"}),
            Map.entry("RefinedSmeltery", new String[] {"GRID", "REFINEDSMELTERY"}),
            Map.entry("ManualMill", new String[] {"GRID", "MANUALMILL"}),
            Map.entry("MetalForge", new String[] {"GRID", "METALFORGE"}),
            Map.entry("MultiBlockCoreFabricator", new String[] {"GRID", "SUPREME_CORE_FABRICATOR"}),
            Map.entry("MultiBlockMagicalFabricator", new String[] {"GRID", "SUPREME_MAGICAL_FABRICATOR"}),
            Map.entry("MultiBlockGearFabricator", new String[] {"GRID", "SUPREME_GEAR_FABRICATOR"}));

    private static final Direction[] AXES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final Direction[] AXES_SYMMETRIC = {Direction.NORTH, Direction.EAST};

    public static void init() {
        for (Map.Entry<String, JsonElement> e : SlimefunData.machines.entrySet()) {
            String name = e.getKey();
            String[] cfg = MODES.get(name);
            if (cfg == null) {
                continue;
            }
            JsonObject def = e.getValue().getAsJsonObject();
            com.google.gson.JsonArray g = def.getAsJsonArray("grid");
            String[] grid = new String[9];
            for (int i = 0; i < 9; i++) {
                JsonElement cell = g.get(i);
                grid[i] = cell.isJsonNull() ? null : cell.getAsString();
            }
            MACHINES.add(new MachineDef(
                    name, grid, def.get("trigger").getAsString(), Mode.valueOf(cfg[0]), cfg[1]));
        }
    }

    public static List<MachineDef> all() {
        return MACHINES;
    }

    public static MachineDef get(String name) {
        for (MachineDef m : MACHINES) {
            if (m.name().equals(name)) {
                return m;
            }
        }
        return null;
    }

    public static void register() {
        UseBlockCallback.EVENT.register(Machines::onUse);
        ServerTickEvents.END_SERVER_TICK.register(server -> KITCHEN_SOUNDS.removeIf(sound -> {
            if (sound.level().getServer() != server || sound.tick() > server.getTickCount()) {
                return false;
            }
            sound.level().playSound(null, sound.pos(), sound.sound(), SoundSource.BLOCKS, sound.volume(), 1.0f);
            return true;
        }));
        ServerLifecycleEvents.SERVER_STOPPED.register(server ->
                KITCHEN_SOUNDS.removeIf(sound -> sound.level().getServer() == server));
    }

    private static InteractionResult onUse(
            Player player, Level level, net.minecraft.world.InteractionHand hand, BlockHitResult hitResult) {
        // one physical click must craft at most once: without the hand guard the
        // interaction chain can re-fire for the other hand and a single click
        // double-crafts (steel ingot instantly remelted into liquid in-game).
        if (level.isClientSide() || hand != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }

        BlockPos clicked = hitResult.getBlockPos();
        for (MachineDef machine : MACHINES) {
            boolean kitchen = "KITCHEN".equals(machine.recipeType());
            if (kitchen ? !canUseKitchen(player) : player.isShiftKeyDown()) {
                continue;
            }
            if (!structureMatches(level, machine.center(clicked), machine)) {
                continue;
            }
            return interact(machine, player, level, clicked);
        }
        return InteractionResult.PASS;
    }

    /**
     * Middle column must match first; then columns 0 and 2 must sit at the
     * same horizontal offset in opposite directions (any of N/E for
     * symmetric structures, all four otherwise).
     */
    public static boolean structureMatches(Level level, BlockPos center, MachineDef machine) {
        String[] grid = machine.grid();
        if (!columnMatches(level, center, grid[1], grid[4], grid[7])) {
            return false;
        }
        for (Direction dir : machine.isSymmetric() ? AXES_SYMMETRIC : AXES) {
            if (columnMatches(level, center.relative(dir), grid[0], grid[3], grid[6])
                    && columnMatches(level, center.relative(dir.getOpposite()), grid[2], grid[5], grid[8])) {
                return true;
            }
        }
        return false;
    }

    private static boolean columnMatches(Level level, BlockPos at, String top, String mid, String bottom) {
        return (mid == null || blockMatches(level.getBlockState(at), mid))
                && (top == null || blockMatches(level.getBlockState(at.above()), top))
                && (bottom == null || blockMatches(level.getBlockState(at.below()), bottom));
    }

    /** Slimefun tag semantics: exact block, or expected and actual sharing a supported tag. */
    private static boolean blockMatches(BlockState actual, String material) {
        Block expected = material.equals("FLINT_AND_STEEL") // smeltery ignition marker
                ? Blocks.FIRE
                : BuiltInRegistries.BLOCK.getValue(
                        Identifier.withDefaultNamespace(material.toLowerCase()));
        if (expected == Blocks.AIR) {
            return true; // not a real block material -> wildcard
        }
        if (actual.is(expected)) {
            return true;
        }
        BlockState expectedState = expected.defaultBlockState();
        for (TagKey<Block> tag : SUPPORTED_TAGS) {
            if (expectedState.is(tag) && actual.is(tag)) {
                return true;
            }
        }
        return false;
    }

    /** Position of the dispenser's grid slot for the matched orientation. */
    public static BlockPos dispenserPos(BlockPos center, MachineDef machine, Level level) {
        String[] grid = machine.grid();
        for (int i = 0; i < 9; i++) {
            if (!"DISPENSER".equals(grid[i])) {
                continue;
            }
            for (Direction dir : machine.isSymmetric() ? AXES_SYMMETRIC : AXES) {
                BlockPos col0 = center.relative(dir);
                BlockPos col2 = center.relative(dir.getOpposite());
                if (columnMatches(level, col0, grid[0], grid[3], grid[6])
                        && columnMatches(level, col2, grid[2], grid[5], grid[8])) {
                    return switch (i % 3) {
                        case 0 -> col0.above(1 - i / 3);
                        case 1 -> center.above(1 - i / 3);
                        default -> col2.above(1 - i / 3);
                    };
                }
            }
        }
        return null;
    }

    public static InteractionResult interact(
            MachineDef machine, Player player, Level level, BlockPos clicked) {
        if ("KITCHEN".equals(machine.recipeType())) {
            return canUseKitchen(player) ? kitchenInteract(machine, player, level, clicked) : InteractionResult.PASS;
        }
        // upstream ElementForge.onInteract: the piston above the forge must face
        // down with air beneath it, or the craft is refused entirely.
        if ("ElementForge".equals(machine.name())) {
            BlockPos pistonPos = clicked.above(2);
            BlockState pistonState = level.getBlockState(pistonPos);
            if (!pistonState.is(Blocks.PISTON)
                    || pistonState.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING) != Direction.DOWN
                    || !level.getBlockState(pistonPos.below()).isAir()) {
                return InteractionResult.FAIL;
            }
        }
        if ("AlchemicStation".equals(machine.name())) {
            return alchemicInteract(machine, player, level, clicked);
        }
        return switch (machine.mode()) {
            case GRID -> gridInteract(machine, player, level, clicked);
            case UNORDERED -> unorderedInteract(machine, player, level, clicked);
            case SINGLE -> singleInteract(machine, player, level, clicked);
            case SPECIAL -> SpecialMachines.interact(machine, player, level, clicked);
        };
    }

    private static DispenserBlockEntity dispenserAt(
            MachineDef machine, Player player, Level level, BlockPos clicked) {
        BlockPos center = machine.center(clicked);
        BlockPos dispPos = dispenserPos(center, machine, level);
        if (dispPos == null || !(level.getBlockEntity(dispPos) instanceof DispenserBlockEntity dispenser)) {
            player.sendSystemMessage(Component.literal("This machine has no dispenser to load."));
            return null;
        }
        return dispenser;
    }

    private static InteractionResult gridInteract(
            MachineDef machine, Player player, Level level, BlockPos clicked) {
        DispenserBlockEntity dispenser = dispenserAt(machine, player, level, clicked);
        if (dispenser == null) {
            return InteractionResult.FAIL;
        }

        SlimefunRecipes.GridRecipe recipe = SlimefunRecipes.matchGrid(machine.recipeType(), dispenser);
        if (recipe == null) {
            boolean empty = true;
            for (int i = 0; i < dispenser.getContainerSize(); i++) {
                empty &= dispenser.getItem(i).isEmpty();
            }
            player.sendSystemMessage(Component.literal(
                    empty ? "The dispenser is empty." : "No recipe found for this pattern."));
            return InteractionResult.FAIL;
        }

        if (!Researches.isUnlocked(player, recipe.out().sfId())) {
            Researches.Research r = Researches.ofItem(recipe.out().sfId());
            player.sendSystemMessage(Component.literal(
                    "You have not researched this yet (" + r.name() + ", " + r.cost() + " XP levels)."));
            return InteractionResult.FAIL;
        }

        ItemStack output = recipe.out().stack();
        // upstream: backpack upgrades keep their contents — the uuid binding IS
        // the storage, so copy it from the consumed backpack ingredient before
        // shrinking (a fresh uuid orphaned the old contents in storage).
        if (com.slimefun.fabric.SlimefunData.backpacks.has(
                com.slimefun.fabric.SlimefunItems.idOf(output))) {
            for (int i = 0; i < dispenser.getContainerSize(); i++) {
                ItemStack slot = dispenser.getItem(i);
                var data = slot.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
                if (!slot.isEmpty() && data != null
                        && com.slimefun.fabric.SlimefunData.backpacks.has(
                                com.slimefun.fabric.SlimefunItems.idOf(slot))) {
                    String uuid = data.copyTag().getStringOr("backpack_uuid", "");
                    if (!uuid.isEmpty()) {
                        var tag = output.getOrDefault(
                                net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                                net.minecraft.world.item.component.CustomData.EMPTY)
                                .copyTag();
                        tag.putString("backpack_uuid", uuid);
                        output.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                                net.minecraft.world.item.component.CustomData.of(tag));
                        break;
                    }
                }
            }
        }
        // upstream MultiBlockMachine.craft: fit is decided against the VIRTUAL
        // post-consumption inventory — a completely full dispenser still crafts
        // because every occupied slot is about to lose one item.
        net.minecraft.world.Container out = findOutputInventoryAfterConsumption(
                level, dispenser, output, recipe.grid());
        if (out == null) {
            player.sendSystemMessage(Component.literal("The machine inventory is full."));
            return InteractionResult.FAIL;
        }

        // upstream MultiBlockMachine consumes the full recipe amount per slot
        // (InvUtils.removeItem(inv, removing.getAmount())) — stacked recipes like
        // supreme fabricator cores (64 per slot) must pay their full cost.
        com.slimefun.fabric.crafting.Ingredient[] recipeGrid = recipe.grid();
        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            ItemStack slot = dispenser.getItem(i);
            if (!slot.isEmpty()) {
                // Horizons seals gate the craft but are never consumed by it;
                // they are spent only as the next Seal's altar catalyst.
                if (recipeGrid[i] != null && isNonConsumed(recipeGrid[i].sfId())) {
                    continue;
                }
                int amount = recipeGrid[i] != null ? recipeGrid[i].count() : 1;
                slot.shrink(Math.min(amount, slot.getCount()));
            }
        }
        Machines.insertInto(out, output);
        dispenser.setChanged();
        level.playSound(null, dispenser.getBlockPos(), SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1.0f, 1.2f);
        dress(machine, level, dispenser.getBlockPos());
        return InteractionResult.FAIL;
    }


    /** SNH multiblock dressing: discipline-coloured craft fx + opt-in rig accent (fx.json data). */
    private static void dress(MachineDef machine, Level level, BlockPos corePos) {
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            com.slimefun.fabric.horizons.MultiblockFx.crafted(machine.name(), server, corePos);
        }
    }

    /** Horizons gateway items (seals) that a recipe may require without consuming. */
    public static boolean isNonConsumed(String sfId) {
        return sfId != null && sfId.startsWith("HZ_SEAL_");
    }

    private static boolean canUseKitchen(Player player) {
        return !player.isSpectator() && Addons.isEnabled("exoticgarden");
    }

    private static InteractionResult kitchenInteract(
            MachineDef machine, Player player, Level level, BlockPos clicked) {
        if (!kitchenResearchUnlocked(player, "KITCHEN", "Kitchen")) {
            return InteractionResult.FAIL;
        }
        DispenserBlockEntity dispenser = dispenserAt(machine, player, level, clicked);
        if (dispenser == null) {
            return InteractionResult.FAIL;
        }
        BlockPos pos = dispenser.getBlockPos();
        FurnaceBlockEntity furnace = null;
        for (Direction d : KITCHEN_FURNACE_ORDER) {
            if (level.getBlockEntity(pos.relative(d)) instanceof FurnaceBlockEntity f) {
                furnace = f;
                break;
            }
        }
        if (furnace == null) {
            player.sendSystemMessage(Component.literal("The kitchen has no furnace to cook with."));
            return InteractionResult.FAIL;
        }
        SlimefunRecipes.GridRecipe recipe = matchKitchenRecipe(dispenser);
        if (recipe == null) {
            player.sendSystemMessage(Component.literal(
                    "Sorry, I could not recognize this Recipe. Please place the Items in the correct pattern into the Dispenser."));
            return InteractionResult.FAIL;
        }
        ItemStack output = recipe.out().stack();
        String outputId = recipe.out().sfId();
        if (outputId != null && !kitchenResearchUnlocked(player, outputId, output.getHoverName().getString())) {
            return InteractionResult.FAIL;
        }
        ItemStack result = furnace.getItem(2);
        if (!result.isEmpty()
                && (result.getCount() < output.getCount() || result.getItem() != output.getItem()
                        || (outputId == null ? !ItemStack.isSameItemSameComponents(result, output)
                                : !outputId.equals(SlimefunItems.idOf(result)))
                        || result.getCount() + output.getCount() > 64)) {
            player.sendSystemMessage(Component.literal("Sorry, my inventory is too full!"));
            return InteractionResult.FAIL;
        }
        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            ItemStack slot = dispenser.getItem(i);
            if (slot.isEmpty()) {
                continue;
            }
            if (slot.is(Items.MILK_BUCKET)) {
                dispenser.setItem(i, new ItemStack(Items.BUCKET));
            } else {
                slot.shrink(1);
            }
        }
        if (result.isEmpty()) {
            furnace.setItem(2, output.copy());
        } else {
            result.grow(output.getCount());
        }
        dispenser.setChanged();
        furnace.setChanged();
        int tick = level.getServer().getTickCount();
        for (int delay = 5; delay <= 30; delay += 5) {
            KITCHEN_SOUNDS.add(new KitchenSound(level, furnace.getBlockPos(), SoundEvents.METAL_PLACE, 7.0f, tick + delay));
        }
        KITCHEN_SOUNDS.add(new KitchenSound(level, furnace.getBlockPos(), SoundEvents.LAVA_EXTINGUISH, 1.0f, tick + 55));
        dress(machine, level, dispenser.getBlockPos());
        return InteractionResult.SUCCESS;
    }

    private static boolean kitchenResearchUnlocked(Player player, String id, String name) {
        if (Researches.isUnlocked(player, id)) {
            return true;
        }
        player.sendSystemMessage(Component.literal(
                "You do not have enough knowledge to understand this. You will need to unlock \"" + name + "\""));
        return false;
    }

    private static SlimefunRecipes.GridRecipe matchKitchenRecipe(DispenserBlockEntity dispenser) {
        recipe: for (SlimefunRecipes.GridRecipe recipe : SlimefunRecipes.gridRecipes("KITCHEN")) {
            boolean hasInput = false;
            for (int i = 0; i < dispenser.getContainerSize(); i++) {
                Ingredient ingredient = recipe.grid()[i];
                ItemStack stack = dispenser.getItem(i);
                if (ingredient == null) {
                    if (!stack.isEmpty()) {
                        continue recipe;
                    }
                } else {
                    hasInput = true;
                    if (!ingredient.matches(stack)) {
                        continue recipe;
                    }
                    if (ingredient.sfId() == null) {
                        if (!stack.getComponentsPatch().isEmpty()) {
                            continue recipe;
                        }
                    } else {
                        SlimefunItems.SfItem def = SlimefunItems.get(ingredient.sfId());
                        if (def == null || stack.getItem() != def.base()) {
                            continue recipe;
                        }
                    }
                }
            }
            if (hasInput) {
                return recipe;
            }
        }
        return null;
    }

    /**
     * PotionExpansion alchemic station (upstream AlchemicStation.java): a powder
     * in dispenser slot 1 plus mundane potions in slots 6-8 brews the matching
     * sight potion. Upstream plays a 9-second brewing animation before the
     * potions transform; here the transformation is instant (documented
     * deviation) — the recipe rules are exact: one powder is consumed and each
     * valid mundane potion slot converts independently.
     */
    private static final Map<String, String> ALCHEMIC_RECIPES = Map.of(
            "COAL_POWDER", "COAL_SIGHT",
            "IRON_POWDER", "IRON_SIGHT",
            "DIAMOND_POWDER", "DIAMOND_SIGHT",
            "GOLD_POWDER", "GOLD_SIGHT",
            "LAPIS_POWDER", "LAPIS_SIGHT",
            "REDSTONE_POWDER", "REDSTONE_SIGHT",
            "EMERALD_POWDER", "EMERALD_SIGHT",
            "QUARTZ_POWDER", "QUARTZ_SIGHT",
            "ANCIENT_DEBRIS_POWDER", "ANCIENT_DEBRIS_SIGHT",
            "COPPER_POWDER", "COPPER_SIGHT");

    private static boolean isMundanePotion(ItemStack stack) {
        if (!stack.is(Items.POTION)) {
            return false;
        }
        var contents = stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        if (contents == null) {
            return false;
        }
        return contents.potion()
                .map(h -> h.is(net.minecraft.world.item.alchemy.Potions.MUNDANE))
                .orElse(false);
    }

    private static InteractionResult alchemicInteract(MachineDef machine, Player player, Level level, BlockPos clicked) {
        BlockPos dispPos = clicked.below();
        if (!(level.getBlockEntity(dispPos) instanceof DispenserBlockEntity dispenser)) {
            return InteractionResult.FAIL;
        }
        String powder = com.slimefun.fabric.SlimefunItems.idOf(dispenser.getItem(1));
        String sight = powder == null ? null : ALCHEMIC_RECIPES.get(powder);
        boolean anyPotion = false;
        for (int i = 6; i <= 8; i++) {
            if (isMundanePotion(dispenser.getItem(i))) {
                anyPotion = true;
                break;
            }
        }
        if (sight == null || !anyPotion) {
            player.sendSystemMessage(Component.literal("No recipe found for this pattern."));
            return InteractionResult.FAIL;
        }
        if (!Researches.isUnlocked(player, sight)) {
            Researches.Research r = Researches.ofItem(sight);
            player.sendSystemMessage(Component.literal(
                    "You have not researched this yet (" + r.name() + ", " + r.cost() + " XP levels)."));
            return InteractionResult.FAIL;
        }
        dispenser.getItem(1).shrink(1);
        ItemStack out = com.slimefun.fabric.SlimefunItems.stack(sight);
        for (int i = 6; i <= 8; i++) {
            if (isMundanePotion(dispenser.getItem(i))) {
                dispenser.setItem(i, out.copy());
            }
        }
        dispenser.setChanged();
        level.playSound(null, dispPos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1.0f, 1.0f);
        dress(machine, level, dispPos);
        return InteractionResult.FAIL;
    }

    private static InteractionResult unorderedInteract(
            MachineDef machine, Player player, Level level, BlockPos clicked) {
        DispenserBlockEntity dispenser = dispenserAt(machine, player, level, clicked);
        if (dispenser == null) {
            return InteractionResult.FAIL;
        }

        SlimefunRecipes.GridRecipe recipe = SlimefunRecipes.matchUnordered(machine.recipeType(), dispenser);
        if (recipe != null) {
            // upstream AbstractSmeltery stops at the first match; no weaker fallback
            if (!Researches.isUnlocked(player, recipe.out().sfId())) {
                player.sendSystemMessage(Component.literal("You have not researched this yet."));
                return InteractionResult.FAIL;
            }
            return craftUnordered(machine, clicked, recipe.grid(), recipe.out().stack(), dispenser, player, level);
        }

        // 1-input default recipes (registerDefaultRecipes pairs) live in the single map.
        SlimefunRecipes.SingleMatch match = SlimefunRecipes.matchSingle(machine.recipeType(), dispenser);
        if (match == null
                || !Researches.isUnlocked(player, match.recipe().out().sfId())) {
            if (match != null) {
                player.sendSystemMessage(Component.literal("You have not researched this yet."));
            } else {
                player.sendSystemMessage(Component.literal("This material cannot be processed."));
            }
            return InteractionResult.FAIL;
        }
        return craftUnordered(machine, clicked,
                new Ingredient[] {match.recipe().in()},
                match.recipe().out().stack(),
                dispenser, player, level);
    }

    private static InteractionResult craftUnordered(
            MachineDef machine, BlockPos clicked, Ingredient[] inputs, ItemStack output,
            DispenserBlockEntity dispenser, Player player, Level level) {
        net.minecraft.world.Container out = findOutputInventory(level, dispenser, output);
        if (out == null) {
            player.sendSystemMessage(Component.literal("The machine inventory is full."));
            return InteractionResult.FAIL;
        }

        for (Ingredient in : inputs) {
            if (in != null) {
                removeFrom(dispenser, in, in.count());
            }
        }
        Machines.insertInto(out, output);
        dispenser.setChanged();
        level.playSound(null, dispenser.getBlockPos(), SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 1.0f, 1.0f);
        dress(machine, level, dispenser.getBlockPos());
        if (machine.recipeType().endsWith("SMELTERY")) {
            consumeFire(player, level, clicked);
        }
        return InteractionResult.FAIL;
    }

    /**
     * Smeltery: 34% of crafts break the fire two blocks below the clicked
     * block unless an adjacent IGNITION_CHAMBER dropper holds a flint&steel
     * (which takes a durability hit instead and keeps the fire lit).
     */
    private static void consumeFire(Player player, Level level, BlockPos clicked) {
        if (level.getRandom().nextInt(100) >= 34) {
            return;
        }
        BlockPos below = clicked.below();
        for (Direction face : new Direction[] {Direction.NORTH, Direction.EAST,
                Direction.SOUTH, Direction.WEST}) {
            BlockPos chamberPos = below.relative(face);
            if (!"IGNITION_CHAMBER".equals(com.slimefun.fabric.SlimefunBlocks.idAt(level, chamberPos))) {
                continue;
            }
            if (level.getBlockEntity(chamberPos)
                    instanceof net.minecraft.world.level.block.entity.DropperBlockEntity dropper) {
                for (int i = 0; i < dropper.getContainerSize(); i++) {
                    ItemStack fas = dropper.getItem(i);
                    if (fas.is(Items.FLINT_AND_STEEL)) {
                        fas.setDamageValue(fas.getDamageValue() + 1);
                        if (fas.getDamageValue() >= fas.getMaxDamage()) {
                            dropper.setItem(i, ItemStack.EMPTY);
                        }
                        dropper.setChanged();
                        return;
                    }
                }
            }
        }
        BlockPos firePos = clicked.below(2);
        if (level.getBlockState(firePos).is(Blocks.FIRE)) {
            level.setBlock(firePos, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private static InteractionResult singleInteract(
            MachineDef machine, Player player, Level level, BlockPos clicked) {
        DispenserBlockEntity dispenser = dispenserAt(machine, player, level, clicked);
        if (dispenser == null) {
            return InteractionResult.FAIL;
        }

        SlimefunRecipes.SingleMatch match = SlimefunRecipes.matchSingle(machine.recipeType(), dispenser);
        if (match == null) {
            player.sendSystemMessage(Component.literal("This material cannot be processed."));
            return InteractionResult.FAIL;
        }
        if (!Researches.isUnlocked(player, match.recipe().out().sfId())) {
            player.sendSystemMessage(Component.literal("You have not researched this yet."));
            return InteractionResult.FAIL;
        }

        ItemStack output = match.recipe().out().stack();
        net.minecraft.world.Container out = findOutputInventory(level, dispenser, output);
        if (out == null) {
            player.sendSystemMessage(Component.literal("The machine inventory is full."));
            return InteractionResult.FAIL;
        }

        dispenser.getItem(match.slot()).shrink(match.recipe().in().count());
        Machines.insertInto(out, output);
        dispenser.setChanged();
        level.playSound(null, dispenser.getBlockPos(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 1.0f, 1.0f);
        dress(machine, level, dispenser.getBlockPos());
        return InteractionResult.FAIL;
    }

    /** Removes up to {@code count} matching items across the dispenser's slots. */
    private static void removeFrom(DispenserBlockEntity dispenser, Ingredient in, int count) {
        for (int i = 0; i < dispenser.getContainerSize() && count > 0; i++) {
            ItemStack slot = dispenser.getItem(i);
            if (in.matchesIgnoreCount(slot)) {
                int take = Math.min(count, slot.getCount());
                slot.shrink(take);
                count -= take;
            }
        }
    }

    /** Merges into matching stacks first, then the first empty slot. Returns the leftover. */
    public static ItemStack insertInto(net.minecraft.world.Container container, ItemStack output) {
        for (int i = 0; i < container.getContainerSize() && !output.isEmpty(); i++) {
            ItemStack slot = container.getItem(i);
            if (ItemStack.isSameItemSameComponents(slot, output) && slot.getCount() < slot.getMaxStackSize()) {
                int move = Math.min(output.getCount(), slot.getMaxStackSize() - slot.getCount());
                slot.grow(move);
                output.shrink(move);
            }
        }
        for (int i = 0; i < container.getContainerSize() && !output.isEmpty(); i++) {
            if (container.getItem(i).isEmpty()) {
                container.setItem(i, output.copyAndClear());
            }
        }
        return output;
    }

    public static boolean canFit(net.minecraft.world.Container container, ItemStack output) {
        int needed = output.getCount();
        for (int i = 0; i < container.getContainerSize() && needed > 0; i++) {
            ItemStack slot = container.getItem(i);
            if (slot.isEmpty()) {
                return true;
            }
            if (ItemStack.isSameItemSameComponents(slot, output)) {
                needed -= slot.getMaxStackSize() - slot.getCount();
            }
        }
        return needed <= 0;
    }

    private static final Direction[] OUTPUT_FACES = {
        Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };

    /**
     * Finds the output inventory: an adjacent Slimefun OUTPUT_CHEST if it has
     * room, else the dispenser itself if the product fits, else null.
     */
    /** Output fit check where the dispenser evaluation simulates the uniform
     *  1-per-slot craft consumption first (upstream createVirtualInventory). */
    public static net.minecraft.world.Container findOutputInventoryAfterConsumption(
            Level level, DispenserBlockEntity dispenser, ItemStack output) {
        return findOutputInventoryAfterConsumption(level, dispenser, output, null);
    }

    public static net.minecraft.world.Container findOutputInventoryAfterConsumption(
            Level level, DispenserBlockEntity dispenser, ItemStack output,
            com.slimefun.fabric.crafting.Ingredient[] perSlotConsumption) {
        for (Direction face : OUTPUT_FACES) {
            BlockPos pos = dispenser.getBlockPos().relative(face);
            if (!"OUTPUT_CHEST".equals(com.slimefun.fabric.SlimefunBlocks.idAt(level, pos))) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof net.minecraft.world.Container chest
                    && canFit(chest, output)) {
                return chest;
            }
        }
        // virtual post-consumption fit on the dispenser itself
        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            ItemStack slot = dispenser.getItem(i);
            int consumed = 1;
            if (perSlotConsumption != null && perSlotConsumption[i] != null) {
                consumed = perSlotConsumption[i].count();
            }
            int afterCount = slot.isEmpty() ? 0 : slot.getCount() - consumed;
            if (afterCount <= 0) {
                return dispenser; // slot becomes empty — output fits
            }
            if (ItemStack.isSameItemSameComponents(slot, output)
                    && afterCount + output.getCount() <= output.getMaxStackSize()) {
                return dispenser; // merges onto the reduced stack
            }
        }
        return null;
    }

    public static net.minecraft.world.Container findOutputInventory(
            Level level, DispenserBlockEntity dispenser, ItemStack output) {
        for (Direction face : OUTPUT_FACES) {
            BlockPos pos = dispenser.getBlockPos().relative(face);
            if (!"OUTPUT_CHEST".equals(com.slimefun.fabric.SlimefunBlocks.idAt(level, pos))) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof net.minecraft.world.Container chest
                    && canFit(chest, output)) {
                return chest;
            }
        }
        return canFit(dispenser, output) ? dispenser : null;
    }
}
