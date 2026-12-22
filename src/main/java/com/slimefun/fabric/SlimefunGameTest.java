package com.slimefun.fabric;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Tag;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import static com.slimefun.fabric.SlimefunItems.stack;
import static com.slimefun.fabric.SlimefunItems.idOf;
import static org.junit.jupiter.api.Assertions.*;

@Tag("gametest")
public class SlimefunGameTest {

    @GameTest(template = "empty")
    public void dataLintHasNoErrors(GameTestHelper helper) {
        helper.succeedWhen(() -> {
            SlimefunData.LINT_ERRORS.clear();
            SlimefunData.loadAll(helper.getLevel().registryAccess());
            assertTrue(SlimefunData.LINT_ERRORS.isEmpty(), "DataLint errors: " + SlimefunData.LINT_ERRORS);
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public void slimefunItemsCanBeStacked(GameTestHelper helper) {
        helper.succeedWhen(() -> {
            ItemStack stack = stack("slimefun:electric_motor");
            assertNotNull(stack);
            assertEquals(1, stack.getCount());
            helper.succeed();
        });
    }

    // ... more tests ...
}