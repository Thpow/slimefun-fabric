package com.slimefun.fabric;

import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.Machines;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;

/**
 * SlimefunWarfare machines and world mechanics (Element Forge, Ion Exchange
 * Separator, Meteor Attractor, and Osmium/Segganesson Meteor drops).
 *
 * <p>Verified against Seggan/SlimefunWarfare upstream sources:
 * <ul>
 *   <li>{@code items/powersuits/ElementForge.java} + {@code Setup.setupSuits}</li>
 *   <li>{@code machines/IonExchangeSeparator.java}</li>
 *   <li>{@code machines/MeteorAttractor.java}</li>
 *   <li>{@code items/blocks/Meteor.java}</li>
 * </ul>
 *
 * <p>Bullet Press, Air Liquefier, Explosive Synthesizer, Boominator 9000, and
 * Elemental Reactor run via the data-driven {@code electric} section in
 * {@code slimefunwarfare.json}. Item/suit mechanics live in
 * {@link WarfareMachinesItems} and are registered from {@link #onInitialize()}.
 *
 * <p>Integrator wiring: register {@code com.slimefun.fabric.WarfareMachines}
 * in {@code fabric.mod.json} main entrypoints or call
 * {@code new WarfareMachines().onInitialize()} from {@code SlimefunMod}.
 */
public final class WarfareMachines implements ModInitializer {

    // ---- Element Forge constants (ElementForge.java + Setup.java) ----
    private static final int PISTON_RETRACT_TICKS = 10;
    private static final Ingredient[] UNPATENTABLIUM_RECIPE = {
        Ingredient.sf("SEGGANESSON", 1),
        Ingredient.sf("ARSENIC", 1),
        Ingredient.sf("SEGGANESSON", 1),
        Ingredient.sf("OSMIUM_DUST", 1),
        Ingredient.sf("OSMIUM_INGOT", 1),
        Ingredient.sf("OSMIUM_DUST", 1),
        Ingredient.sf("SEGGANESSON", 1),
        Ingredient.sf("ARSENIC", 1),
        Ingredient.sf("SEGGANESSON", 1)
    };
    private static final Direction[] HORIZONTAL = {
        Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };

    // ---- Ion Exchange Separator constants (IonExchangeSeparator.java) ----
    public static final int ION_TOTAL_TICKS = 60 * 5 * 2; // 600 SF ticks = 300s
    private static final String ION_RESULT_KEY = "ion_result";
    public static final List<String> RARE_EARTH_IDS = List.of(
            "LANTHANUM_INGOT",
            "NEODYMIUM_INGOT",
            "GADOLINIUM_INGOT",
            "TERBIUM_INGOT",
            "DYSPROSIUM_INGOT",
            "HOLMIUM_INGOT",
            "ERBIUM_INGOT",
            "YTTERBIUM_INGOT");

    // ---- Meteor Attractor constants (MeteorAttractor.java + config.yml) ----
    public static final int METEOR_COOLDOWN_MINUTES = 1;
    public static final long METEOR_COOLDOWN_TICKS = METEOR_COOLDOWN_MINUTES * 60L * 20L;
    public static final int METEOR_MIN_MINUTES = 10;
    public static final int METEOR_MAX_MINUTES = 30;
    public static final int METEOR_DROP_RADIUS = 100;
    public static final int SEGGANESSON_CHANCE_PERCENT = 25;
    private static final int METEOR_PLACE_DELAY_TICKS = 2;

    private record ScheduledTask(ServerLevel level, long dueTick, Runnable action) {}

    private static final Map<UUID, Long> ATTRACTOR_COOLDOWNS = new HashMap<>();
    private static final List<ScheduledTask> SCHEDULED = new ArrayList<>();

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register(WarfareMachines::onUseBlock);
        PlayerBlockBreakEvents.BEFORE.register(WarfareMachines::onBeforeBreak);
        ServerTickEvents.END_SERVER_TICK.register(WarfareMachines::onServerTick);
        WarfareMachinesItems.register();
    }

    // ---------------- Block interaction ----------------

    private static InteractionResult onUseBlock(
            Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND
                || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        String sfId = SlimefunBlocks.idAt(level, pos);
        if ("METEOR_ATTRACTOR".equals(sfId)) {
            if (SlimefunItems.disabledFor(serverLevel.getServer(), "METEOR_ATTRACTOR")) {
                return InteractionResult.PASS;
            }
            if (!Researches.isUnlocked(player, "METEOR_ATTRACTOR")) {
                player.sendSystemMessage(Component.literal(
                        "You don't have the required research to use METEOR_ATTRACTOR."));
                return InteractionResult.FAIL;
            }
            activateMeteorAttractor(player, serverLevel, pos);
            return InteractionResult.SUCCESS;
        }
        if (!player.isShiftKeyDown() && level.getBlockState(pos).is(Blocks.SMITHING_TABLE)) {
            return interactElementForge(player, level, pos);
        }
        return InteractionResult.PASS;
    }

    // ---------------- Element Forge (ElementForge.java) ----------------

    /**
     * Checks whether {@code smithingPos} is the trigger block of a valid
     * Element Forge multiblock (default Netherite corners, down-facing
     * piston, Nether Brick walls, hopper, smithing table, dispenser) and runs
     * the matching recipe if present.
     *
     * @return {@link InteractionResult#PASS} when the block is not an Element
     *         Forge, or {@link InteractionResult#FAIL} when handled (matching
     *         {@link Machines#interact} so the smithing GUI does not open).
     */
    public static InteractionResult interactElementForge(
            Player player, Level level, BlockPos smithingPos) {
        if (!level.getBlockState(smithingPos).is(Blocks.SMITHING_TABLE)) {
            return InteractionResult.PASS;
        }
        BlockPos dispenserPos = matchElementForge(level, smithingPos);
        if (dispenserPos == null) {
            return InteractionResult.PASS;
        }
        BlockPos pistonPos = smithingPos.above(2);
        BlockPos airPos = smithingPos.above();
        BlockState pistonState = level.getBlockState(pistonPos);
        if (!pistonState.is(Blocks.PISTON)
                || pistonState.getValue(BlockStateProperties.FACING) != Direction.DOWN
                || !level.getBlockState(airPos).isAir()) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(dispenserPos) instanceof DispenserBlockEntity dispenser)) {
            player.sendSystemMessage(Component.literal("Could not locate dispenser!")
                    .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }

        Ingredient out = matchElementForgeRecipe(dispenser);
        if (out == null) {
            player.sendSystemMessage(Component.literal("No recipe found for this pattern."));
            return InteractionResult.FAIL;
        }
        if (out.sfId() != null && !Researches.isUnlocked(player, out.sfId())) {
            Researches.Research research = Researches.ofItem(out.sfId());
            String detail = research == null
                    ? ""
                    : " (" + research.name() + ", " + research.cost() + " XP levels)";
            player.sendSystemMessage(Component.literal(
                    "You have not researched this yet" + detail + "."));
            return InteractionResult.FAIL;
        }
        ItemStack output = out.stack();
        Container outputInv = Machines.findOutputInventoryAfterConsumption(level, dispenser, output);
        if (outputInv == null) {
            player.sendSystemMessage(Component.literal("The machine inventory is full."));
            return InteractionResult.FAIL;
        }

        for (int i = 0; i < 9 && i < dispenser.getContainerSize(); i++) {
            ItemStack slot = dispenser.getItem(i);
            if (!slot.isEmpty()) {
                slot.shrink(1);
            }
        }
        Machines.insertInto(outputInv, output);
        dispenser.setChanged();

        // Piston extend animation matching upstream ElementForge#movePiston.
        setElementForgePiston(level, pistonPos, true);
        if (level instanceof ServerLevel serverLevel) {
            long due = serverLevel.getServer().getTickCount() + PISTON_RETRACT_TICKS;
            SCHEDULED.add(new ScheduledTask(serverLevel, due,
                    () -> setElementForgePiston(serverLevel, pistonPos, false)));
        }
        return InteractionResult.FAIL;
    }

    /** Returns the dispenser BlockPos for a matching Element Forge, or null. */
    private static BlockPos matchElementForge(Level level, BlockPos smithingPos) {
        BlockPos airPos = smithingPos.above();
        BlockPos pistonPos = smithingPos.above(2);
        BlockState pistonState = level.getBlockState(pistonPos);
        if (!level.getBlockState(airPos).isAir()
                || !pistonState.is(Blocks.PISTON)
                || pistonState.getValue(BlockStateProperties.FACING) != Direction.DOWN) {
            return null;
        }
        for (Direction dir : HORIZONTAL) {
            BlockPos hopperSide = smithingPos.relative(dir);
            BlockPos dispenserSide = smithingPos.relative(dir.getOpposite());
            boolean hopperCol = level.getBlockState(hopperSide).is(Blocks.HOPPER)
                    && level.getBlockState(hopperSide.above()).is(Blocks.NETHER_BRICK_WALL)
                    && level.getBlockState(hopperSide.above(2)).is(Blocks.NETHERITE_BLOCK);
            boolean dispenserCol = level.getBlockState(dispenserSide).is(Blocks.DISPENSER)
                    && level.getBlockState(dispenserSide.above()).is(Blocks.NETHER_BRICK_WALL)
                    && level.getBlockState(dispenserSide.above(2)).is(Blocks.NETHERITE_BLOCK);
            if (hopperCol && dispenserCol) {
                return dispenserSide;
            }
        }
        return null;
    }

    private static Ingredient matchElementForgeRecipe(DispenserBlockEntity dispenser) {
        for (SlimefunRecipes.GridRecipe recipe : SlimefunRecipes.gridRecipes("ELEMENT_FORGE")) {
            if (matchesGridExact(dispenser, recipe.grid())) {
                return recipe.out();
            }
        }
        if (SlimefunItems.get("UNPATENTABLIUM") != null
                && matchesGridExact(dispenser, UNPATENTABLIUM_RECIPE)) {
            return Ingredient.sf("UNPATENTABLIUM", 1);
        }
        return null;
    }

    private static boolean matchesGridExact(DispenserBlockEntity dispenser, Ingredient[] grid) {
        for (int i = 0; i < 9; i++) {
            ItemStack slot = i < dispenser.getContainerSize() ? dispenser.getItem(i) : ItemStack.EMPTY;
            Ingredient want = grid[i];
            if (want == null) {
                if (!slot.isEmpty()) {
                    return false;
                }
            } else if (!want.matchesIgnoreCount(slot)) {
                return false;
            }
        }
        return true;
    }

    private static void setElementForgePiston(Level level, BlockPos pistonPos, boolean extended) {
        BlockState pistonState = level.getBlockState(pistonPos);
        if (!pistonState.is(Blocks.PISTON)) {
            return;
        }
        BlockPos headPos = pistonPos.below();
        level.setBlock(pistonPos, pistonState.setValue(BlockStateProperties.EXTENDED, extended), 2);
        if (extended) {
            level.setBlock(headPos, Blocks.PISTON_HEAD.defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.DOWN), 2);
            level.playSound(null, pistonPos, SoundEvents.PISTON_CONTRACT,
                    SoundSource.BLOCKS, 0.5f, 0.5f);
        } else if (level.getBlockState(headPos).is(Blocks.PISTON_HEAD)) {
            level.setBlock(headPos, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    // ---------------- Ion Exchange Separator (IonExchangeSeparator.java) ----------------

    /**
     * Advances one Ion Exchange Separator block by one Slimefun tick.
     *
     * @return true when work was done and the machine should draw energy.
     */
    public static boolean tickIonExchangeSeparator(
            SlimefunStorage storage, CompoundTag state, RandomSource random) {
        String pendingResult = state.getStringOr(ION_RESULT_KEY, "");
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack slot = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (!slot.isEmpty() && "MONAZITE".equals(SlimefunItems.idOf(slot))) {
                if (pendingResult.isEmpty()) {
                    List<String> pool = rareEarthPool();
                    if (pool.isEmpty()) {
                        return false;
                    }
                    String result = pool.get(random.nextInt(pool.size()));
                    if (outputSlot(state, SlimefunItems.stack(result)) < 0) {
                        return false;
                    }
                    state.putString(ION_RESULT_KEY, result);
                    state.putInt("progress", 0);
                    state.putInt("progress_max", ION_TOTAL_TICKS);
                } else {
                    int progress = state.getIntOr("progress", 0);
                    if (progress < ION_TOTAL_TICKS) {
                        state.putInt("progress", progress + 1);
                    } else {
                        ItemStack output = SlimefunItems.get(pendingResult) != null
                                ? SlimefunItems.stack(pendingResult) : ItemStack.EMPTY;
                        if (output.isEmpty() || !pushOutput(state, output)) {
                            return false;
                        }
                        slot.shrink(1);
                        writeSlot(inv, i, slot);
                        state.put("in", inv);
                        state.remove(ION_RESULT_KEY);
                        state.putInt("progress", 0);
                        state.putInt("progress_max", 0);
                    }
                }
                storage.touchMachines();
                return true;
            }
        }
        return false;
    }

    /** Available rare-earth outputs matching upstream IonExchangeSeparator constructor. */
    public static List<String> rareEarthPool() {
        List<String> pool = new ArrayList<>();
        for (String id : RARE_EARTH_IDS) {
            if (SlimefunItems.get(id) != null) {
                pool.add(id);
            }
        }
        if (SlimefunItems.get("MATERIAL_BASTNAESITE_INGOT") != null) {
            pool.add("MATERIAL_BASTNAESITE_INGOT");
        }
        return pool;
    }

    private static int outputSlot(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack cur = i < out.size() ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty() || (ItemStack.isSameItemSameComponents(cur, stack)
                    && cur.getCount() + stack.getCount() <= cur.getMaxStackSize())) {
                return i;
            }
        }
        return -1;
    }

    private static boolean pushOutput(CompoundTag state, ItemStack stack) {
        int slot = outputSlot(state, stack);
        if (slot < 0) {
            return false;
        }
        ListTag out = state.getListOrEmpty("out");
        ItemStack current = Electric.decodeStack(out.getCompoundOrEmpty(slot));
        writeSlot(out, slot, stack.copyWithCount(current.getCount() + stack.getCount()));
        state.put("out", out);
        return true;
    }

    private static void writeSlot(ListTag list, int i, ItemStack stack) {
        while (list.size() <= i) {
            list.add(new CompoundTag());
        }
        list.set(i, Electric.encodeStack(stack));
    }

    // ---------------- Meteor Attractor (MeteorAttractor.java) ----------------

    /**
     * Activates a Meteor Attractor for {@code player} with the upstream
     * 1-minute cooldown and 10–30 minute random impact delay.
     *
     * @return true if a meteor was scheduled, false if on cooldown.
     */
    public static boolean activateMeteorAttractor(
            Player player, ServerLevel level, BlockPos attractorPos) {
        long now = level.getServer().getTickCount();
        UUID uuid = player.getUUID();
        Long last = ATTRACTOR_COOLDOWNS.get(uuid);
        if (last != null && now - last < METEOR_COOLDOWN_TICKS) {
            player.sendSystemMessage(Component.literal(
                    "The Meteor Attractor has a " + METEOR_COOLDOWN_MINUTES + " minute cooldown")
                    .withStyle(ChatFormatting.RED));
            return false;
        }
        ATTRACTOR_COOLDOWNS.put(uuid, now);
        RandomSource random = level.getRandom();
        int mins = METEOR_MIN_MINUTES + random.nextInt(METEOR_MAX_MINUTES - METEOR_MIN_MINUTES + 1);
        player.sendSystemMessage(Component.literal("Sending meteor in " + mins + " minutes"));
        long due = now + mins * 60L * 20L;
        SCHEDULED.add(new ScheduledTask(level, due, () -> dropMeteor(level, attractorPos, level.getRandom())));
        return true;
    }

    /** Clears cooldown state for {@code playerId} (used by tests). */
    public static void clearAttractorCooldown(UUID playerId) {
        ATTRACTOR_COOLDOWNS.remove(playerId);
    }

    /** Drops a meteor within ±100 blocks of {@code attractorPos}. */
    public static BlockPos dropMeteor(ServerLevel level, BlockPos attractorPos, RandomSource random) {
        int span = METEOR_DROP_RADIUS * 2 + 1;
        int x = attractorPos.getX() + random.nextInt(span) - METEOR_DROP_RADIUS;
        int z = attractorPos.getZ() + random.nextInt(span) - METEOR_DROP_RADIUS;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        level.explode(null, x + 0.5, y, z + 0.5, 4.0f, false, Level.ExplosionInteraction.BLOCK);
        long due = level.getServer().getTickCount() + METEOR_PLACE_DELAY_TICKS;
        SCHEDULED.add(new ScheduledTask(level, due, () -> placeMeteor(level, x, z, level.getRandom())));
        return new BlockPos(x, y, z);
    }

    /** Places an Osmium (75%) or Segganesson (25%) meteor block at (x, surface, z). */
    public static BlockPos placeMeteor(ServerLevel level, int x, int z, RandomSource random) {
        String meteorId = random.nextInt(100) < SEGGANESSON_CHANCE_PERCENT
                ? "SEGGANESSON_METEOR" : "OSMIUM_METEOR";
        return placeSpecificMeteor(level, x, z, meteorId);
    }

    /** Places the specified meteor block at (x, surface, z) and records it in storage. */
    public static BlockPos placeSpecificMeteor(ServerLevel level, int x, int z, String meteorId) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        BlockPos landing = new BlockPos(x, y, z);
        if (!level.getBlockState(landing).isAir() && !level.getBlockState(landing).canBeReplaced()) {
            landing = landing.above();
        }
        placeMeteorBlock(level, landing, meteorId);
        return landing;
    }

    public static void placeMeteorBlock(ServerLevel level, BlockPos pos, String meteorId) {
        Block block = "SEGGANESSON_METEOR".equals(meteorId) ? Blocks.DIAMOND_ORE : Blocks.IRON_ORE;
        level.setBlock(pos, block.defaultBlockState(), 3);
        String dim = level.dimension().identifier().toString();
        SlimefunStorage.get(level.getServer()).putBlock(
                dim, pos.getX(), pos.getY(), pos.getZ(), meteorId);
    }

    // ---------------- Meteor drops (Meteor.java) ----------------

    /** Output item ID when breaking a meteor without Silk Touch. */
    public static String meteorDropId(String meteorId) {
        return "OSMIUM_METEOR".equals(meteorId) ? "OSMIUM_DUST" : "SEGGANESSON";
    }

    /** Exact upstream Fortune logic: 1 base + {@code fortune} independent 50% rolls. */
    public static int meteorDropCount(int fortune, RandomSource random) {
        int count = 1;
        for (int i = 0; i < fortune; i++) {
            if (random.nextBoolean()) {
                count++;
            }
        }
        return count;
    }

    static boolean onBeforeBreak(
            Level level, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        if (level.isClientSide()) {
            return true;
        }
        String id = SlimefunBlocks.idAt(level, pos);
        if (!"OSMIUM_METEOR".equals(id) && !"SEGGANESSON_METEOR".equals(id)) {
            return true;
        }
        ItemStack tool = player.getMainHandItem();
        if (enchantLevel(level, tool, "silk_touch") > 0) {
            // SlimefunBlockDropMixin drops the meteor block item itself.
            return true;
        }
        String dropId = meteorDropId(id);
        int count = meteorDropCount(enchantLevel(level, tool, "fortune"), level.getRandom());
        String dim = level.dimension().identifier().toString();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.clearMachineState(dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ());
        level.removeBlock(pos, false);
        if (!player.isCreative() && SlimefunItems.get(dropId) != null) {
            ItemStack drop = SlimefunItems.stack(dropId);
            drop.setCount(count);
            Block.popResource(level, pos, drop);
        }
        return false;
    }

    private static int enchantLevel(Level level, ItemStack tool, String id) {
        ItemEnchantments ench = tool.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (ench.isEmpty()) {
            return 0;
        }
        var lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        return lookup.get(ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace(id)))
                .map(ench::getLevel)
                .orElse(0);
    }

    // ---------------- Server tick ----------------

    private static void onServerTick(MinecraftServer server) {
        long now = server.getTickCount();
        if (!SCHEDULED.isEmpty()) {
            List<Runnable> ready = null;
            for (var it = SCHEDULED.iterator(); it.hasNext();) {
                ScheduledTask task = it.next();
                if (now >= task.dueTick()) {
                    if (ready == null) {
                        ready = new ArrayList<>();
                    }
                    ready.add(task.action());
                    it.remove();
                }
            }
            if (ready != null) {
                for (Runnable action : ready) {
                    action.run();
                }
            }
        }
    }
}
