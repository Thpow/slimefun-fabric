package com.slimefun.fabric;

import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.Machines;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;

/**
 * ExoticGarden's Kitchen multiblock, ported from upstream items/Kitchen.java.
 *
 * <p>Structure center column (clicked block first): iron trapdoor with brick
 * stairs above and a dispenser below; one side has a stone pressure plate over
 * a furnace and the opposite side a bookshelf over a crafting table, both with
 * their upstream top blocks. Matching is positional and exact like upstream's
 * 9-slot dispenser inventory comparison. Cooking has no progress timer: the
 * output is put straight into the furnace result slot, milk buckets turn into
 * empty buckets, and the upstream metal/lava sound sequence is scheduled.
 */
public final class ExoticKitchen implements ModInitializer {

    private static final String[] FALLBACK_GRID = {
            "BRICK_STAIRS", "BRICK_STAIRS", "BRICKS",
            "STONE_PRESSURE_PLATE", "IRON_TRAPDOOR", "BOOKSHELF",
            "FURNACE", "DISPENSER", "CRAFTING_TABLE"};

    private record SoundTask(Level level, BlockPos pos, int ticksLeft,
            SoundEvent sound, float volume) {}

    private static final List<SoundTask> SOUND_TASKS = new ArrayList<>();
    private static Machines.MachineDef kitchen;

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register(ExoticKitchen::onUse);
        ServerTickEvents.END_SERVER_TICK.register(server -> tickSounds());
    }

    private static InteractionResult onUse(Player player, Level level,
            InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        Machines.MachineDef machine = machine();
        BlockPos clicked = hit.getBlockPos();
        if (!Machines.structureMatches(level, machine.center(clicked), machine)) {
            return InteractionResult.PASS;
        }
        return interact(player, level, clicked);
    }

    /** Structure matcher exposed for behavioral tests. */
    public static boolean structureMatches(Level level, BlockPos clicked) {
        Machines.MachineDef machine = machine();
        return Machines.structureMatches(level, machine.center(clicked), machine);
    }

    private static Machines.MachineDef machine() {
        if (kitchen != null) {
            return kitchen;
        }
        String[] grid = FALLBACK_GRID;
        String trigger = "SELF";
        if (SlimefunData.machines != null && SlimefunData.machines.has("Kitchen")) {
            var def = SlimefunData.machines.getAsJsonObject("Kitchen");
            if (def.has("grid") && def.getAsJsonArray("grid").size() == 9) {
                grid = new String[9];
                for (int i = 0; i < 9; i++) {
                    var cell = def.getAsJsonArray("grid").get(i);
                    grid[i] = cell.isJsonNull() ? null : cell.getAsString();
                }
            }
            if (def.has("trigger")) {
                trigger = def.get("trigger").getAsString();
            }
        }
        kitchen = new Machines.MachineDef("Kitchen", grid, trigger,
                Machines.Mode.GRID, "KITCHEN");
        return kitchen;
    }

    /**
     * Upstream Kitchen.onInteract. The clicked block is the iron trapdoor;
     * the dispenser is always directly below it.
     */
    public static InteractionResult interact(Player player, Level level, BlockPos clicked) {
        if (!Researches.isUnlocked(player, "KITCHEN")) {
            player.sendSystemMessage(Component.literal(
                    "You don't have the required research to use the Kitchen."));
            return InteractionResult.FAIL;
        }
        if (!(level.getBlockEntity(clicked.below()) instanceof DispenserBlockEntity dispenser)) {
            return InteractionResult.FAIL;
        }
        FurnaceBlockEntity furnace = locateFurnace(level, clicked.below());
        if (furnace == null) {
            return InteractionResult.FAIL;
        }

        SlimefunRecipes.GridRecipe recipe = matchRecipe(dispenser);
        if (recipe == null) {
            player.sendSystemMessage(Component.literal("Sorry, I don't know this recipe."));
            return InteractionResult.FAIL;
        }

        ItemStack output = recipe.out().stack();
        String outputId = recipe.out().sfId();
        if (outputId != null && !Researches.isUnlocked(player, outputId)) {
            player.sendSystemMessage(Component.literal("You have not researched this yet."));
            return InteractionResult.FAIL;
        }

        ItemStack result = furnace.getItem(2);
        boolean canFit = result.isEmpty()
                || (sameOutput(result, output) && result.getCount() + output.getCount() <= 64);
        if (!canFit) {
            player.sendSystemMessage(Component.literal("This machine's inventory is full."));
            return InteractionResult.FAIL;
        }

        // ItemUtils.consumeItem(item, item == MILK_BUCKET): milk leaves a bucket,
        // every other occupied slot loses exactly one item regardless of count.
        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            ItemStack slot = dispenser.getItem(i);
            if (slot.isEmpty()) {
                continue;
            }
            if (slot.is(Items.MILK_BUCKET) && slot.getCount() == 1) {
                dispenser.setItem(i, new ItemStack(Items.BUCKET));
            } else {
                slot.shrink(1);
            }
        }
        dispenser.setChanged();

        if (result.isEmpty()) {
            furnace.setItem(2, output);
        } else {
            result.grow(output.getCount());
        }
        furnace.setChanged();

        // Upstream: BLOCK_METAL_PLACE at 5..30 ticks, lava extinguish at 55.
        for (int i = 1; i < 7; i++) {
            scheduleSound(level, furnace.getBlockPos(), i * 5,
                    SoundEvents.METAL_PLACE, 7.0f);
        }
        scheduleSound(level, furnace.getBlockPos(), 55,
                SoundEvents.LAVA_EXTINGUISH, 1.0f);
        return InteractionResult.FAIL;
    }

    /** Upstream locateFurnace order: east, west, north, otherwise south. */
    private static FurnaceBlockEntity locateFurnace(Level level, BlockPos dispenser) {
        Direction[] order = {Direction.EAST, Direction.WEST, Direction.NORTH, Direction.SOUTH};
        for (Direction direction : order) {
            BlockPos pos = dispenser.relative(direction);
            if (level.getBlockState(pos).is(Blocks.FURNACE)
                    && level.getBlockEntity(pos) instanceof FurnaceBlockEntity furnace) {
                return furnace;
            }
        }
        return null;
    }

    /** Exact positional Kitchen recipe matching; empty recipe cells must be empty. */
    public static SlimefunRecipes.GridRecipe matchRecipe(DispenserBlockEntity dispenser) {
        outer:
        for (SlimefunRecipes.GridRecipe recipe : SlimefunRecipes.gridRecipes("KITCHEN")) {
            Ingredient[] grid = recipe.grid();
            for (int i = 0; i < 9; i++) {
               
