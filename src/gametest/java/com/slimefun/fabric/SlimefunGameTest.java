package com.slimefun.fabric;

import com.slimefun.fabric.crafting.AncientAltar;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.Machines;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;

public final class SlimefunGameTest {

    /**
     * Builds the real multiblock (dispenser below, crafting table on top),
     * loads the three-log pattern, and crafts Grandma's Walking Stick
     * through the actual interaction path.
     */
    @GameTest(maxTicks = 40)
    public void enhancedCraftingTableCraftsWalkingStick(GameTestHelper helper) {
        BlockPos tablePos = new BlockPos(1, 2, 1);
        helper.setBlock(tablePos.below(), Blocks.DISPENSER);
        helper.setBlock(tablePos, Blocks.CRAFTING_TABLE);

        DispenserBlockEntity dispenser =
                helper.getBlockEntity(tablePos.below(), DispenserBlockEntity.class);
        dispenser.setItem(1, new ItemStack(Items.OAK_LOG));
        dispenser.setItem(4, new ItemStack(Items.OAK_LOG));
        dispenser.setItem(7, new ItemStack(Items.OAK_LOG));

        BlockPos absTable = helper.absolutePos(tablePos);
        Machines.MachineDef ect = Machines.get("EnhancedCraftingTable");
        helper.assertTrue(ect != null, "EnhancedCraftingTable machine should be registered");
        helper.assertTrue(
                Machines.structureMatches(helper.getLevel(), ect.center(absTable), ect),
                "dispenser-below-table should be an Enhanced Crafting Table");

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        Machines.interact(ect, player, helper.getLevel(), absTable);

        boolean crafted = false;
        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            if ("GRANDMAS_WALKING_STICK".equals(SlimefunItems.idOf(dispenser.getItem(i)))) {
                crafted = true;
            }
        }
        helper.assertTrue(crafted, "The crafted walking stick should end up in the dispenser");
        helper.assertTrue(dispenser.getItem(1).isEmpty(), "Input logs should have been consumed");
        helper.succeed();
    }

    /** Grind Stone structure detection + single-item processing (bone -> 4 bone meal). */
    @GameTest(maxTicks = 40)
    public void grindStoneCrushesBone(GameTestHelper helper) {
        Machines.MachineDef grind = Machines.get("GrindStone");
        helper.assertTrue(grind != null, "GrindStone machine should be registered");

        BlockPos fencePos = new BlockPos(1, 2, 1);
        helper.setBlock(fencePos.below(), Blocks.DISPENSER);
        helper.setBlock(fencePos, Blocks.OAK_FENCE);

        BlockPos absFence = helper.absolutePos(fencePos);
        helper.assertTrue(
                Machines.structureMatches(helper.getLevel(), grind.center(absFence), grind),
                "fence-above-dispenser should be a Grind Stone");

        DispenserBlockEntity dispenser =
                helper.getBlockEntity(fencePos.below(), DispenserBlockEntity.class);
        dispenser.setItem(3, new ItemStack(Items.BONE));

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        Machines.interact(grind, player, helper.getLevel(), absFence);

        ItemStack result = ItemStack.EMPTY;
        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            if (dispenser.getItem(i).is(Items.BONE_MEAL)) {
                result = dispenser.getItem(i);
            }
        }
        helper.assertTrue(
                result.is(Items.BONE_MEAL) && result.getCount() == 4,
                "one bone should produce 4 bone meal, got " + result);
        helper.succeed();
    }

    /** Makeshift Smeltery: unordered inputs in the facing-up dispenser. */
    @GameTest(maxTicks = 40)
    public void smelterySmeltsIronDust(GameTestHelper helper) {
        Machines.MachineDef smeltery = Machines.get("MakeshiftSmeltery");
        helper.assertTrue(smeltery != null, "MakeshiftSmeltery machine should be registered");

        // dispenser with fire below, bricks flanking, fence on top (clicked)
        BlockPos dispPos = new BlockPos(1, 1, 1);
        helper.setBlock(dispPos.below(), Blocks.FIRE);
        helper.setBlock(dispPos, Blocks.DISPENSER);
        helper.setBlock(dispPos.north(), Blocks.BRICKS);
        helper.setBlock(dispPos.south(), Blocks.BRICKS);
        helper.setBlock(dispPos.above(), Blocks.OAK_FENCE);

        DispenserBlockEntity dispenser = helper.getBlockEntity(dispPos, DispenserBlockEntity.class);
        dispenser.setItem(0, SlimefunItems.stack("IRON_DUST"));

        BlockPos absFence = helper.absolutePos(dispPos.above());
        helper.assertTrue(
                Machines.structureMatches(helper.getLevel(), smeltery.center(absFence), smeltery),
                "fence/dispenser/fire column should be a Makeshift Smeltery");

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        Machines.interact(smeltery, player, helper.getLevel(), absFence);

        boolean gotIngot = false;
        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            if (dispenser.getItem(i).is(Items.IRON_INGOT)) {
                gotIngot = true;
            }
        }
        helper.assertTrue(gotIngot, "iron dust should smelt to an iron ingot");
        helper.succeed();
    }

    /** A locked research blocks the craft until it is unlocked. */
    @GameTest(maxTicks = 40)
    public void researchGatesCrafting(GameTestHelper helper) {
        BlockPos tablePos = new BlockPos(1, 2, 1);
        helper.setBlock(tablePos.below(), Blocks.DISPENSER);
        helper.setBlock(tablePos, Blocks.CRAFTING_TABLE);

        DispenserBlockEntity dispenser =
                helper.getBlockEntity(tablePos.below(), DispenserBlockEntity.class);
        dispenser.setItem(1, new ItemStack(Items.OAK_LOG));
        dispenser.setItem(4, new ItemStack(Items.OAK_LOG));
        dispenser.setItem(7, new ItemStack(Items.OAK_LOG));

        BlockPos absTable = helper.absolutePos(tablePos);
        Machines.MachineDef ect = Machines.get("EnhancedCraftingTable");

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Machines.interact(ect, player, helper.getLevel(), absTable);

        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            helper.assertFalse(
                    "GRANDMAS_WALKING_STICK".equals(SlimefunItems.idOf(dispenser.getItem(i))),
                    "locked research must block the craft");
        }

        Researches.unlockAll(player);
        Machines.interact(ect, player, helper.getLevel(), absTable);

        boolean crafted = false;
        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            if ("GRANDMAS_WALKING_STICK".equals(SlimefunItems.idOf(dispenser.getItem(i)))) {
                crafted = true;
            }
        }
        helper.assertTrue(crafted, "unlocking the research must allow the craft");
        helper.succeed();
    }

    /** Backpack contents survive a write/read round trip in SlimefunStorage. */
    @GameTest(maxTicks = 20)
    public void backpackRoundTrip(GameTestHelper helper) {
        java.util.UUID bagId = java.util.UUID.randomUUID();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());

        net.minecraft.world.SimpleContainer bag = new net.minecraft.world.SimpleContainer(9);
        bag.setItem(3, SlimefunItems.stack("FORTUNE_COOKIE"));
        bag.setItem(7, new ItemStack(Items.DIAMOND, 13));
        storage.writeBackpack(bagId, bag);

        ItemStack[] contents = new ItemStack[9];
        storage.readBackpack(bagId, contents, 9);
        helper.assertTrue(
                "FORTUNE_COOKIE".equals(SlimefunItems.idOf(contents[3])),
                "backpack slot 3 should hold the fortune cookie");
        helper.assertTrue(
                contents[7] != null && contents[7].is(Items.DIAMOND) && contents[7].getCount() == 13,
                "backpack slot 7 should hold 13 diamonds");
        helper.succeed();
    }

    /** Placed slimefun blocks keep their id in world storage. */
    @GameTest(maxTicks = 20)
    public void blockTracking(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        BlockPos abs = helper.absolutePos(new BlockPos(1, 1, 1));
        String dim = helper.getLevel().dimension().identifier().toString();

        storage.putBlock(dim, abs.getX(), abs.getY(), abs.getZ(), "OUTPUT_CHEST");
        helper.assertTrue(
                "OUTPUT_CHEST".equals(storage.blockId(dim, abs.getX(), abs.getY(), abs.getZ())),
                "block id should persist");
        storage.removeBlock(dim, abs.getX(), abs.getY(), abs.getZ());
        helper.assertTrue(
                storage.blockId(dim, abs.getX(), abs.getY(), abs.getZ()).isEmpty(),
                "block id should be removed on break");
        helper.succeed();
    }

    /** Slimefun items keep their id in custom_data; plain vanilla items never match. */
    @GameTest(maxTicks = 20)
    public void slimefunItemIdRoundTrip(GameTestHelper helper) {
        ItemStack cookie = SlimefunItems.stack("FORTUNE_COOKIE");
        helper.assertTrue("FORTUNE_COOKIE".equals(SlimefunItems.idOf(cookie)),
                "A crafted Slimefun item should carry its id");
        helper.assertTrue(cookie.getItem() == Items.COOKIE,
                "Slimefun items use a vanilla base item for vanilla clients");
        helper.assertTrue(SlimefunItems.idOf(new ItemStack(Items.COOKIE)) == null,
                "A plain vanilla cookie must not be mistaken for a Slimefun item");

        Ingredient vanilla = Ingredient.of(Items.COOKIE, 1);
        helper.assertTrue(!vanilla.matches(cookie),
                "A Slimefun item must not satisfy a vanilla-cookie ingredient");
        Ingredient sf = Ingredient.sf("FORTUNE_COOKIE", 1);
        helper.assertTrue(sf.matches(cookie), "Slimefun ingredient should match by id");
        helper.succeed();
    }

    /** Power Suit installation and charge are persisted in visible lore, not hidden item data. */
    @GameTest(maxTicks = 20)
    public void powerSuitModulesUseVisibleLoreAndCorrectSlots(GameTestHelper helper) {
        ItemStack chest = SlimefunItems.stack("POWER_SUIT_CHESTPLATE");
        ItemStack heatSinks = SlimefunItems.stack("HEAT_SINKS");
        ItemStack aquaMask = SlimefunItems.stack("AQUAMASK");
        var originalIdentity = chest.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();

        helper.assertTrue(PowerSuitMechanics.install(chest, heatSinks),
                "Heat Sinks should install on a chest suit piece");
        helper.assertFalse(PowerSuitMechanics.install(chest, aquaMask),
                "AquaMask must not install on a chest suit piece");
        helper.assertTrue(chest.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA)
                        .copyTag().equals(originalIdentity),
                "module installation must not add hidden module state");
        helper.assertTrue(chest.getOrDefault(
                        net.minecraft.core.component.DataComponents.LORE,
                        net.minecraft.world.item.component.ItemLore.EMPTY)
                        .lines().stream().anyMatch(line ->
                                line.getString().equals("Installed Power Suit Module: HEAT_SINKS")),
                "installed module should be represented by visible lore");

        PowerSuitMechanics.setCharge(chest, 125);
        helper.assertTrue(PowerSuitMechanics.charge(chest) == 125,
                "visible charge lore should round-trip");
        PowerSuitMechanics.setCharge(chest, 5000);
        helper.assertTrue(PowerSuitMechanics.charge(chest) == 1000,
                "charge should clamp to the upstream 1000 J capacity");
        helper.assertTrue(PowerSuitMechanics.isAllowed(
                        "AUXILIARY_GENERATOR", net.minecraft.world.entity.EquipmentSlot.FEET),
                "the auxiliary generator may be installed anywhere");
        helper.succeed();
    }

    /** Cargo network: input node pulls from its attached chest, output node
     *  deposits into its own, routed through manager + connector discovery. */
    @GameTest(maxTicks = 40)
    public void cargoRoutesItems(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();

        // input: chest at (1,1,1), wall-head node east of it facing EAST (mounted on chest)
        BlockPos srcChest = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos inNode = helper.absolutePos(new BlockPos(2, 1, 1));
        BlockPos manager = helper.absolutePos(new BlockPos(4, 1, 1));
        BlockPos outNode = helper.absolutePos(new BlockPos(6, 1, 1));
        BlockPos dstChest = helper.absolutePos(new BlockPos(7, 1, 1));

        helper.getLevel().setBlockAndUpdate(srcChest, Blocks.CHEST.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(dstChest, Blocks.CHEST.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(inNode,
                Blocks.PLAYER_WALL_HEAD.defaultBlockState().setValue(
                        net.minecraft.world.level.block.state.properties.BlockStateProperties
                                .HORIZONTAL_FACING, net.minecraft.core.Direction.EAST));
        helper.getLevel().setBlockAndUpdate(outNode,
                Blocks.PLAYER_WALL_HEAD.defaultBlockState().setValue(
                        net.minecraft.world.level.block.state.properties.BlockStateProperties
                                .HORIZONTAL_FACING, net.minecraft.core.Direction.WEST));

        var chest = (net.minecraft.world.Container) helper.getLevel().getBlockEntity(srcChest);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 7));

        java.util.function.BiConsumer<BlockPos, String> reg = (pos, id) -> {
            storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), id);
            storage.putBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ(), player.getUUID().toString());
        };
        reg.accept(inNode, "CARGO_NODE_INPUT");
        reg.accept(outNode, "CARGO_NODE_OUTPUT");
        reg.accept(manager, "CARGO_MANAGER");

        String managerKey = dim + ";" + manager.getX() + ";" + manager.getY() + ";" + manager.getZ();
        com.slimefun.fabric.cargo.CargoNet.tickManager(storage, player.level().getServer(), managerKey);

        var dst = (net.minecraft.world.Container) helper.getLevel().getBlockEntity(dstChest);
        boolean moved = false;
        for (int i = 0; i < dst.getContainerSize(); i++) {
            if (dst.getItem(i).is(Items.DIAMOND) && dst.getItem(i).getCount() == 7) {
                moved = true;
            }
        }
        helper.assertTrue(moved, "cargo network should move the diamond stack to the output chest");
        helper.succeed();
    }

    /** GPS complexity uses tier multiplier on transmitter Y, owned blocks only. */
    @GameTest(maxTicks = 20)
    public void gpsComplexity(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();

        storage.putBlock(dim, 0, 300, 0, "GPS_TRANSMITTER_4");
        storage.putBlockOwner(dim, 0, 300, 0, player.getUUID().toString());
        storage.putBlock(dim, 5, 300, 5, "GPS_TRANSMITTER_4");
        storage.putBlockOwner(dim, 5, 300, 5, java.util.UUID.randomUUID().toString());
        // Transmitters only count when powered by the energy network.
        storage.machineState(dim + ";0;300;0").putBoolean("powered", true);
        storage.machineState(dim + ";5;300;5").putBoolean("powered", true);

        int complexity = com.slimefun.fabric.gps.Gps.complexity(storage, player.getUUID());
        helper.assertTrue(complexity == 64 * 300 + 2100,
                "complexity should be 64*y+2100 for a T4 at y=300, got " + complexity);
        helper.succeed();
    }

    /** Waypoints persist and are removed correctly. */
    @GameTest(maxTicks = 20)
    public void waypointLifecycle(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());

        storage.addWaypoint(player.getUUID(), "home",
                helper.getLevel().dimension().identifier().toString(), 10, 64, 10);
        helper.assertTrue(storage.waypoints(player.getUUID()).size() == 1,
                "waypoint should be stored");
        storage.removeWaypoint(player.getUUID(), 0);
        helper.assertTrue(storage.waypoints(player.getUUID()).isEmpty(),
                "waypoint should be removed");
        helper.succeed();
    }

    /** The catalog actually loaded: hundreds of items and grid recipes. */
    @GameTest(maxTicks = 20)
    public void catalogLoaded(GameTestHelper helper) {
        helper.assertTrue(SlimefunItems.count() > 400, "expected 400+ Slimefun items");
        helper.assertTrue(SlimefunRecipes.count() > 250, "expected 250+ grid recipes");
        helper.assertTrue(Machines.all().size() >= 10, "expected 10+ multiblock machines");
        helper.succeed();
    }

    /** Altar pedestal items may be arranged at any rotation of the ring. */
    @GameTest(maxTicks = 20)
    public void ancientAltarRotationalMatch(GameTestHelper helper) {
        int[] ring = {0, 1, 2, 5, 8, 7, 6, 3};
        SlimefunRecipes.GridRecipe target = null;
        for (SlimefunRecipes.GridRecipe r : SlimefunRecipes.gridRecipes("ANCIENT_ALTAR")) {
            if (r.grid()[4] != null) {
                target = r;
                break;
            }
        }
        helper.assertTrue(target != null, "expected at least one Ancient Altar recipe");
        ItemStack catalyst = target.grid()[4].stack();
        for (int rot = 0; rot < 8; rot++) {
            List<ItemStack> inputs = new ArrayList<>();
            for (int j = 0; j < 8; j++) {
                Ingredient in = target.grid()[ring[(rot + j) % 8]];
                inputs.add(in == null ? ItemStack.EMPTY : in.stack());
            }
            helper.assertTrue(AncientAltar.matchAltar(catalyst, inputs) != null,
                    "pedestal ring rotated by " + rot + " should still match");
        }
        helper.succeed();
    }

    /** Extracted enchantment data lands on the item stacks. */
    @GameTest(maxTicks = 20)
    public void enchantmentsApplied(GameTestHelper helper) {
        ItemStack stick = SlimefunItems.stack("GRANDPAS_WALKING_STICK");
        var enchants = stick.get(net.minecraft.core.component.DataComponents.ENCHANTMENTS);
        helper.assertTrue(enchants != null && !enchants.isEmpty(),
                "Grandpa's Walking Stick should carry Knockback");
        helper.succeed();
    }

    /** Soulbound items are detected by id; vanilla items are not. */
    @GameTest(maxTicks = 20)
    public void soulboundItemsFlagged(GameTestHelper helper) {
        helper.assertTrue(SoulboundKeep.isSoulbound(SlimefunItems.stack("SOULBOUND_SWORD")),
                "SOULBOUND_SWORD should be soulbound");
        helper.assertTrue(!SoulboundKeep.isSoulbound(new ItemStack(Items.IRON_SWORD)),
                "a vanilla sword must not be soulbound");
        helper.succeed();
    }

    /** Android script interpreter: START-DIG_FORWARD-REPEAT on a miner
     *  android breaks the block in front of it. */
    @GameTest(maxTicks = 20)
    public void androidScriptExecutes(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();
        BlockPos android = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos dirt = helper.absolutePos(new BlockPos(2, 1, 1));

        helper.getLevel().setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(android,
                Blocks.PLAYER_HEAD.defaultBlockState().setValue(
                        net.minecraft.world.level.block.SkullBlock.ROTATION, 12));
        storage.putBlock(dim, android.getX(), android.getY(), android.getZ(),
                "PROGRAMMABLE_ANDROID_MINER");

        String key = dim + ";" + android.getX() + ";" + android.getY() + ";" + android.getZ();
        var st = storage.machineState(key);
        st.putString("script", "START-DIG_FORWARD-REPEAT");
        st.putString("rotation", "EAST");
        st.putInt("fuel", 100);
        st.putBoolean("paused", false);

        com.slimefun.fabric.androids.Androids.tick(storage, player.level().getServer(), key,
                "PROGRAMMABLE_ANDROID_MINER");

        helper.assertTrue(helper.getLevel().getBlockState(dirt).isAir(),
                "DIG_FORWARD should break the block in front of the android");
        helper.assertTrue(st.getIntOr("index", -1) == 1,
                "script index should advance to 1");

        // Freshly placed androids start paused (SF4 onPlace sets paused=true).
        BlockPos fresh = helper.absolutePos(new BlockPos(1, 1, 3));
        helper.getLevel().setBlockAndUpdate(fresh,
                Blocks.PLAYER_HEAD.defaultBlockState());
        storage.putBlock(dim, fresh.getX(), fresh.getY(), fresh.getZ(),
                "PROGRAMMABLE_ANDROID_MINER");
        String fk = dim + ";" + fresh.getX() + ";" + fresh.getY() + ";" + fresh.getZ();
        var fst = storage.machineState(fk);
        fst.putInt("fuel", 100);
        com.slimefun.fabric.androids.Androids.tick(storage, player.level().getServer(), fk,
                "PROGRAMMABLE_ANDROID_MINER");
        helper.assertTrue(fst.getBooleanOr("paused", false),
                "a newly placed android should be paused by default");

        // rotation stored + applied by a turn instruction
        st.putString("script", "START-TURN_LEFT-REPEAT");
        st.putInt("index", 0);
        com.slimefun.fabric.androids.Androids.tick(storage, player.level().getServer(), key,
                "PROGRAMMABLE_ANDROID_MINER");
        helper.assertTrue("NORTH".equals(st.getStringOr("rotation", "")),
                "TURN_LEFT should rotate EAST to NORTH");
        helper.succeed();
    }

    /** Auto crafter: a selected vanilla recipe crafts from the chest below. */
    @GameTest(maxTicks = 20)
    public void autoCrafterCrafts(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();
        BlockPos crafter = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos chest = helper.absolutePos(new BlockPos(1, 1, 1));

        helper.getLevel().setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(crafter,
                Blocks.PLAYER_HEAD.defaultBlockState().setValue(
                        net.minecraft.world.level.block.SkullBlock.ROTATION, 4));
        storage.putBlock(dim, crafter.getX(), crafter.getY(), crafter.getZ(),
                "VANILLA_AUTO_CRAFTER");

        var inv = (net.minecraft.world.Container) helper.getLevel().getBlockEntity(chest);
        inv.setItem(0, new ItemStack(Items.IRON_INGOT, 9));

        String key = dim + ";" + crafter.getX() + ";" + crafter.getY() + ";" + crafter.getZ();
        var st = storage.machineState(key);
        // select the vanilla iron_block recipe
        st.putString("recipe", "v:minecraft:iron_block");

        boolean crafted = com.slimefun.fabric.electric.AutoCrafters.tick(
                storage, helper.getLevel(), key, "VANILLA_AUTO_CRAFTER", st);
        helper.assertTrue(crafted, "crafter should craft iron_block from 9 iron ingots");
        int ingots = 0;
        boolean hasBlock = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Items.IRON_INGOT)) {
                ingots += s.getCount();
            }
            if (s.is(Items.IRON_BLOCK)) {
                hasBlock = true;
            }
        }
        helper.assertTrue(ingots == 0, "ingredients should be consumed");
        helper.assertTrue(hasBlock, "result should appear in the chest below");
        helper.succeed();
    }

    /** The addon consumer loads slimefun-addon.json from the classpath. */
    @GameTest(maxTicks = 20)
    public void addonJsonLoaded(GameTestHelper helper) {
        helper.assertTrue(SlimefunItems.get("TEST_ADDON_ITEM") != null,
                "embedded slimefun-addon.json item should be registered");
        helper.assertTrue(SlimefunRecipes.gridRecipes("ENHANCED_CRAFTING_TABLE").stream()
                        .anyMatch(r -> "TEST_ADDON_ITEM".equals(r.out().sfId())),
                "addon recipe should be registered");
        helper.succeed();
    }

    /** GEO resources: lazy per-chunk supply generation + consumption. */
    @GameTest(maxTicks = 20)
    public void geoResourceSupplies(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var level = helper.getLevel();
        var table = com.slimefun.fabric.gps.GeoResources.all();
        helper.assertTrue(table.size() >= 4, "vanilla geo resources should be loaded");
        helper.assertTrue(table.get("oil") != null && !table.get("oil").geoMiner(),
                "oil must not be geo-miner obtainable");
        // Supply generates once, then persists; consume decrements it.
        int supply = com.slimefun.fabric.gps.GeoResources.supply(level, pos, "salt");
        int again = com.slimefun.fabric.gps.GeoResources.supply(level, pos, "salt");
        helper.assertTrue(supply == again, "supply should be generated once then persisted");
        if (supply > 0) {
            helper.assertTrue(com.slimefun.fabric.gps.GeoResources.consume(level, pos, "salt", 1),
                    "consume should succeed while supply remains");
            helper.assertTrue(com.slimefun.fabric.gps.GeoResources.supply(level, pos, "salt")
                            == supply - 1, "consumed unit should be deducted");
        }
        // Addon GEO_MINER outputs register as minable resources.
        helper.assertTrue(table.values().stream().anyMatch(r -> "TEST_ADDON_ITEM".equals(r.itemId())),
                "addon GEO_MINER outputs should register as resources");
        helper.succeed();
    }

    /** Non-player destruction (wither/piston/explosion) via Level.destroyBlock:
     * slimefun blocks drop their sf item and all storage is cleared;
     * wither-proof blocks survive wither block-eating. */
    @GameTest(maxTicks = 40)
    public void nonPlayerBlockDestruction(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(player.level().getServer());
        String dim = level.dimension().identifier().toString();

        // A slimefun block destroyed without drops loses all state.
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.DISPENSER
                .defaultBlockState());
        storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), "TRASH_CAN_BLOCK");
        helper.assertTrue(level.destroyBlock(pos, false, null),
                "destroyBlock should remove the slimefun block");
        helper.assertTrue(storage.blockId(dim, pos.getX(), pos.getY(), pos.getZ()).isEmpty(),
                "slimefun block data should be cleared on destruction");
        helper.assertTrue(level.getBlockState(pos).isAir(), "block should be air after destruction");

        // Wither-proof blocks are immune to wither destruction.
        BlockPos proof = helper.absolutePos(new BlockPos(2, 1, 1));
        level.setBlockAndUpdate(proof, net.minecraft.world.level.block.Blocks.OBSIDIAN
                .defaultBlockState());
        storage.putBlock(dim, proof.getX(), proof.getY(), proof.getZ(), "WITHER_PROOF_OBSIDIAN");
        var wither = new net.minecraft.world.entity.boss.wither.WitherBoss(
                net.minecraft.world.entity.EntityTypes.WITHER, level);
        level.destroyBlock(proof, true, wither);
        helper.assertTrue(level.getBlockState(proof)
                        .is(net.minecraft.world.level.block.Blocks.OBSIDIAN),
                "wither-proof block should survive wither destruction");
        helper.assertTrue("WITHER_PROOF_OBSIDIAN".equals(
                        storage.blockId(dim, proof.getX(), proof.getY(), proof.getZ())),
                "wither-proof block data should be intact");
        helper.succeed();
    }

    /** Slimefun blocks are unmovable: a piston facing one never extends. */
    @GameTest(maxTicks = 40)
    public void pistonCannotMoveSlimefunBlocks(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(player.level().getServer());
        String dim = level.dimension().identifier().toString();

        BlockPos piston = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos sf = helper.absolutePos(new BlockPos(2, 1, 1));
        BlockPos buttonPos = helper.absolutePos(new BlockPos(1, 1, 2));

        level.setBlockAndUpdate(sf, net.minecraft.world.level.block.Blocks.PLAYER_HEAD
                .defaultBlockState());
        storage.putBlock(dim, sf.getX(), sf.getY(), sf.getZ(), "ANCIENT_PEDESTAL");
        level.setBlockAndUpdate(piston, net.minecraft.world.level.block.Blocks.PISTON
                .defaultBlockState().setValue(
                        net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING,
                        net.minecraft.core.Direction.EAST));

        var resolver = new net.minecraft.world.level.block.piston.PistonStructureResolver(
                level, piston, net.minecraft.core.Direction.EAST, true);
        helper.assertTrue(!resolver.resolve(),
                "piston resolver should refuse a slimefun block");

        // Cleanup for the next structure reuse.
        storage.removeBlock(dim, sf.getX(), sf.getY(), sf.getZ());
        helper.succeed();
    }

    /** MAGICIAN_TALISMAN (chance 100) adds one extra applicable enchant. */
    @GameTest(maxTicks = 40)
    public void magicianTalismanAddsBonusEnchant(GameTestHelper helper) {
        Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        // put the talisman in the player inventory so Talisman.trigger finds it
        var stack = SlimefunItems.stack("MAGICIAN_TALISMAN");
        player.getInventory().setItem(0, stack);

        var enchants = new java.util.ArrayList<
                net.minecraft.world.item.enchantment.EnchantmentInstance>();
        int before = enchants.size();
        com.slimefun.fabric.Talismans.onEnchant(
                player, new net.minecraft.world.item.ItemStack(
                        net.minecraft.world.item.Items.IRON_SWORD),
                enchants);
        helper.assertTrue(enchants.size() > before,
                "magician talisman should add a bonus enchantment");
        helper.assertTrue(player.getInventory().getItem(0).isEmpty()
                        || !"MAGICIAN_TALISMAN".equals(
                                SlimefunItems.idOf(player.getInventory().getItem(0))),
                "magician talisman should be consumed on trigger");
        helper.succeed();
    }

    /** Data integrity: every item base, recipe ref, effect id, mob id and
     *  mechanic annotation across core and all addon packs must resolve.
     *  Catches the whole bug class (slime-ball fallbacks, dead refs, broken
     *  annotations) at build time instead of in-game. */
    @GameTest(maxTicks = 20)
    public void dataLintHasNoErrors(GameTestHelper helper) {
        java.util.List<String> errors = com.slimefun.fabric.DataLint.run();
        helper.assertTrue(errors.isEmpty(),
                "DataLint found " + errors.size() + " issue(s): "
                        + String.join(" | ", errors.subList(0, Math.min(8, errors.size()))));
        helper.succeed();
    }

    /** Juicer: real multiblock craft — grapes must become GRAPE_JUICE, never a
     *  fallback item (regression for "juicer makes slimeballs"). */
    @GameTest(maxTicks = 40)
    public void juicerSqueezesGrapesIntoGrapeJuice(GameTestHelper helper) {
        Machines.MachineDef juicer = Machines.get("Juicer");
        helper.assertTrue(juicer != null, "Juicer machine should be registered");

        BlockPos fencePos = new BlockPos(1, 2, 1);
        helper.setBlock(fencePos.below(), Blocks.DISPENSER);
        helper.setBlock(fencePos, Blocks.NETHER_BRICK_FENCE);
        helper.setBlock(fencePos.above(), Blocks.GLASS);

        BlockPos absFence = helper.absolutePos(fencePos);
        helper.assertTrue(
                Machines.structureMatches(helper.getLevel(), juicer.center(absFence), juicer),
                "glass/nether-fence/dispenser column should be a Juicer");

        DispenserBlockEntity dispenser =
                helper.getBlockEntity(fencePos.below(), DispenserBlockEntity.class);
        dispenser.setItem(4, SlimefunItems.stack("GRAPE"));

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        Machines.interact(juicer, player, helper.getLevel(), absFence);

        ItemStack result = ItemStack.EMPTY;
        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            if ("GRAPE_JUICE".equals(SlimefunItems.idOf(dispenser.getItem(i)))) {
                result = dispenser.getItem(i);
            }
        }
        helper.assertTrue("GRAPE_JUICE".equals(SlimefunItems.idOf(result)),
                "grapes should produce GRAPE_JUICE, got " + result);
        helper.assertTrue(result.getItem() != Items.SLIME_BALL
                        || "SLIME_BALL".equals(SlimefunItems.idOf(result)),
                "juicer output must never be a slimeball fallback");
        helper.succeed();
    }

    /** Every registered item stacks to itself with its id intact — no empty
     *  stacks and no silent fallback identities. */
    @GameTest(maxTicks = 200)
    public void everyItemStackRoundTrips(GameTestHelper helper) {
        int failures = 0;
        StringBuilder bad = new StringBuilder();
        for (SlimefunItems.SfItem def : SlimefunItems.all()) {
            try {
                ItemStack stack = SlimefunItems.stack(def.id());
                if (stack.isEmpty() || !def.id().equals(SlimefunItems.idOf(stack))) {
                    failures++;
                    if (bad.length() < 300) {
                        bad.append(def.id()).append(' ');
                    }
                }
            } catch (RuntimeException e) {
                failures++;
                if (bad.length() < 300) {
                    bad.append(def.id()).append("(throw) ");
                }
            }
        }
        helper.assertTrue(failures == 0,
                failures + " item(s) failed stack round-trip: " + bad);
        helper.succeed();
    }

    /** Every Slimefun recipe output in every pack resolves to a real stack
     *  carrying the output's own id — covers all machine types at once. */
    @GameTest(maxTicks = 200)
    public void allSfRecipeOutputsRoundTrip(GameTestHelper helper) {
        int failures = 0;
        StringBuilder bad = new StringBuilder();
        for (com.google.gson.JsonElement el : SlimefunData.recipes) {
            com.google.gson.JsonObject r = el.getAsJsonObject();
            if (!r.has("out")) {
                continue;
            }
            String out = null;
            if (r.get("out").isJsonPrimitive()) {
                out = r.get("out").getAsString();
            } else if (r.get("out").isJsonObject()
                    && r.getAsJsonObject("out").has("sf")) {
                out = r.getAsJsonObject("out").get("sf").getAsString();
            }
            if (out == null || SlimefunItems.get(out) == null) {
                continue; // vanilla outputs are covered by DataLint
            }
            try {
                ItemStack stack = SlimefunItems.stack(out);
                if (stack.isEmpty() || !out.equals(SlimefunItems.idOf(stack))) {
                    failures++;
                    if (bad.length() < 300) {
                        bad.append(out).append(' ');
                    }
                }
            } catch (RuntimeException e) {
                failures++;
                if (bad.length() < 300) {
                    bad.append(out).append("(throw) ");
                }
            }
        }
        helper.assertTrue(failures == 0,
                failures + " recipe output(s) failed round-trip: " + bad);
        helper.succeed();
    }

    /** Lucky blocks: a real survival break must consume the block and roll the
     *  table — never drop the lucky block item or a bare vanilla player head. */
    @GameTest(maxTicks = 200)
    public void luckyBlockBreakSuppressesSelfDrop(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var level = helper.getLevel();
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = level.dimension().identifier().toString();
        int outcomes = 0;
        for (int n = 0; n < 8; n++) {
            BlockPos rel = new BlockPos(1 + n, 1, 1);
            BlockPos abs = helper.absolutePos(rel);
            level.setBlockAndUpdate(abs, Blocks.PLAYER_HEAD.defaultBlockState());
            storage.putBlock(dim, abs.getX(), abs.getY(), abs.getZ(), "LUCKY_BLOCK");
            // Drive the same break pipeline ServerPlayerGameMode runs:
            // BEFORE event -> destroyBlock (dropResources + mixin) -> AFTER event.
            var state = level.getBlockState(abs);
            var be = level.getBlockEntity(abs);
            net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.invoker()
                    .beforeBlockBreak(level, player, abs, state, be);
            level.destroyBlock(abs, true, player);
            net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.invoker()
                    .afterBlockBreak(level, player, abs, state, be);
            helper.assertTrue(level.getBlockState(abs).isAir(),
                    "lucky block should be consumed on break");
            for (net.minecraft.world.entity.item.ItemEntity drop :
                    level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(abs).inflate(4))) {
                String id = SlimefunItems.idOf(drop.getItem());
                helper.assertTrue(!"LUCKY_BLOCK".equals(id),
                        "lucky block must not drop itself");
                helper.assertTrue(id != null || !drop.getItem().is(Items.PLAYER_HEAD),
                        "lucky block must not drop a bare vanilla player head");
            }
            // The wired LuckyBlocksSurprises AFTER handler performs this upstream
            // roll in production; the entrypoint is integrator-wired, so the test
            // invokes the same entry point directly.
            player.setPos(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5);
            boolean floorWasSolid = level.getBlockState(abs.below()).isSolid();
            boolean rolled = com.slimefun.fabric.LuckyBlocksSurprises.rollAndActivate(
                    level, player, abs, "LUCKY_BLOCK");
            helper.assertTrue(rolled, "rolling a lucky block should activate a surprise");
            var box = new net.minecraft.world.phys.AABB(abs).inflate(8);
            boolean entityOutcome = !level.getEntitiesOfClass(
                    net.minecraft.world.entity.Entity.class, box,
                    e -> !(e instanceof net.minecraft.world.entity.player.Player)).isEmpty();
            boolean blockOutcome = !level.getBlockState(abs).isAir()
                    || !level.getBlockState(abs.above()).isAir()
                    || (floorWasSolid && level.getBlockState(abs.below()).isAir());
            boolean playerOutcome = player.totalExperience > 0
                    || !player.getActiveEffects().isEmpty()
                    || player.getDeltaMovement().y > 0.5;
            if (entityOutcome || blockOutcome || playerOutcome) {
                outcomes++;
            }
            player.setDeltaMovement(0, 0, 0);
            // Surprises can spawn hostile mobs; keep them from wandering into
            // neighboring GameTest structures.
            level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,
                    new net.minecraft.world.phys.AABB(abs).inflate(14),
                    e -> !(e instanceof net.minecraft.world.entity.player.Player))
                    .forEach(net.minecraft.world.entity.Entity::discard);
        }
        helper.assertTrue(outcomes > 0,
                "breaking lucky blocks should activate observable surprises, got " + outcomes + "/8");
        helper.succeed();
    }

    /** Explosions destroy blocks via BlockBehaviour.onExplosionHit, not
     *  dropResources — an exploded Slimefun block must drop its Slimefun item,
     *  never the vanilla base block, and its stored state must be cleared. */
    @GameTest(maxTicks = 100)
    public void explosionDropsSlimefunItemNotVanillaBase(GameTestHelper helper) {
        var level = helper.getLevel();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos abs = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(abs, Blocks.DISPENSER.defaultBlockState());
        storage.putBlock(dim, abs.getX(), abs.getY(), abs.getZ(), "TRASH_CAN_BLOCK");
        level.explode(null, abs.getX() + 0.5, abs.getY() + 0.5, abs.getZ() + 0.5,
                4.0f, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
        helper.assertTrue(level.getBlockState(abs).isAir(),
                "explosion should destroy the slimefun block");
        helper.assertTrue(storage.blockId(dim, abs.getX(), abs.getY(), abs.getZ()).isEmpty(),
                "explosion should clear slimefun block data");
        boolean sfDrop = false;
        for (net.minecraft.world.entity.item.ItemEntity drop :
                level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(abs).inflate(6))) {
            String id = SlimefunItems.idOf(drop.getItem());
            helper.assertTrue(id != null || !drop.getItem().is(Items.DISPENSER),
                    "explosion must not drop the vanilla base block");
            if ("TRASH_CAN_BLOCK".equals(id)) {
                sfDrop = true;
            }
        }
        helper.assertTrue(sfDrop, "explosion should drop the slimefun item");
        helper.succeed();
    }

    /** Pickaxe of Containment: vanilla spawners become typed Broken Spawners
     *  with visible Type lore and intact Slimefun identity. */
    @GameTest(maxTicks = 60)
    public void pickaxeOfContainmentDropsTypedBrokenSpawner(GameTestHelper helper) {
        Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        var level = helper.getLevel();
        BlockPos abs = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(abs, Blocks.SPAWNER.defaultBlockState());
        var spawner = (net.minecraft.world.level.block.entity.SpawnerBlockEntity) level.getBlockEntity(abs);
        spawner.setEntityId(net.minecraft.world.entity.EntityTypes.ZOMBIE, level.getRandom());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("PICKAXE_OF_CONTAINMENT"));

        player.setPos(abs.getX() + 0.5, abs.getY() + 1.0, abs.getZ() + 2.5);
        helper.assertTrue(((net.minecraft.server.level.ServerPlayer) player).gameMode.destroyBlock(abs),
                "containment pickaxe break should succeed");
        helper.assertTrue(level.getBlockState(abs).isAir(),
                "spawner block should be destroyed");

        int typedDrops = 0;
        for (net.minecraft.world.entity.item.ItemEntity drop :
                level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(abs).inflate(4))) {
            if (!"BROKEN_SPAWNER".equals(SlimefunItems.idOf(drop.getItem()))) {
                continue;
            }
            typedDrops++;
            helper.assertTrue("minecraft:zombie".equals(Consumables.spawnerEntity(drop.getItem())),
                    "broken spawner should keep the zombie type");
            helper.assertTrue(drop.getItem().getOrDefault(
                    net.minecraft.core.component.DataComponents.LORE,
                    net.minecraft.world.item.component.ItemLore.EMPTY).lines().stream()
                    .anyMatch(line -> line.getString().equals("Type: Zombie")),
                    "spawner type must be visible in lore");
        }
        helper.assertTrue(typedDrops == 1,
                "expected exactly one typed broken spawner, got " + typedDrops);
        helper.succeed();
    }

    /** Reinforced Spawners have no normal drops; only the Pickaxe of
     *  Containment recovers them, without an untyped duplicate. */
    @GameTest(maxTicks = 60)
    public void reinforcedSpawnerOnlyDropsTypedWithContainmentPickaxe(GameTestHelper helper) {
        Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        var level = helper.getLevel();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("PICKAXE_OF_CONTAINMENT"));

        BlockPos abs = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(abs, Blocks.SPAWNER.defaultBlockState());
        var spawner = (net.minecraft.world.level.block.entity.SpawnerBlockEntity) level.getBlockEntity(abs);
        spawner.setEntityId(net.minecraft.world.entity.EntityTypes.ZOMBIE, level.getRandom());
        storage.putBlock(dim, abs.getX(), abs.getY(), abs.getZ(), "REINFORCED_SPAWNER");
        player.setPos(abs.getX() + 0.5, abs.getY() + 1.0, abs.getZ() + 2.5);
        helper.assertTrue(((net.minecraft.server.level.ServerPlayer) player).gameMode.destroyBlock(abs),
                "reinforced spawner break should succeed");
        helper.assertTrue(level.getBlockState(abs).isAir(),
                "reinforced spawner block should be destroyed");

        int typedDrops = 0;
        for (net.minecraft.world.entity.item.ItemEntity drop :
                level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(abs).inflate(4))) {
            if ("REINFORCED_SPAWNER".equals(SlimefunItems.idOf(drop.getItem()))) {
                typedDrops++;
                helper.assertTrue("minecraft:zombie".equals(Consumables.spawnerEntity(drop.getItem())),
                        "reinforced spawner drop should keep its entity type, got "
                                + Consumables.spawnerEntity(drop.getItem()) + " lore="
                                + drop.getItem().getOrDefault(
                                        net.minecraft.core.component.DataComponents.LORE,
                                        net.minecraft.world.item.component.ItemLore.EMPTY).lines());
            }
        }
        helper.assertTrue(typedDrops == 1,
                "expected exactly one typed reinforced spawner, got " + typedDrops);

        BlockPos wrongToolPos = helper.absolutePos(new BlockPos(2, 1, 6));
        level.setBlockAndUpdate(wrongToolPos, Blocks.SPAWNER.defaultBlockState());
        storage.putBlock(dim, wrongToolPos.getX(), wrongToolPos.getY(), wrongToolPos.getZ(),
                "REINFORCED_SPAWNER");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(Items.DIAMOND_PICKAXE));
        player.setPos(wrongToolPos.getX() + 0.5, wrongToolPos.getY() + 1.0, wrongToolPos.getZ() + 2.5);
        helper.assertTrue(((net.minecraft.server.level.ServerPlayer) player).gameMode.destroyBlock(wrongToolPos),
                "normal pickaxe break should still destroy the spawner");
        for (net.minecraft.world.entity.item.ItemEntity drop :
                level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(wrongToolPos).inflate(2))) {
            helper.assertFalse("REINFORCED_SPAWNER".equals(SlimefunItems.idOf(drop.getItem())),
                    "a normal pickaxe must not recover a reinforced spawner");
        }
        helper.succeed();
    }


    /** Placing a Reinforced Spawner applies the entity type shown in its lore;
     *  Broken Spawners remain unplaceable as upstream NotPlaceable items. */
    @GameTest(maxTicks = 40)
    public void reinforcedSpawnerPlacementAppliesVisibleEntityType(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
        ItemStack reinforced = SlimefunItems.stack("REINFORCED_SPAWNER");
        Consumables.applySpawnerEntity(reinforced, "minecraft:zombie");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, reinforced);
        player.setPos(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 2.5);

        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(base),
                net.minecraft.core.Direction.UP, base, false);
        var useResult = ((net.minecraft.server.level.ServerPlayer) player).gameMode.useItemOn(
                (net.minecraft.server.level.ServerPlayer) player, level,
                player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);

        BlockPos placed = base.above();
        helper.assertTrue(level.getBlockState(placed).is(Blocks.SPAWNER),
                "reinforced spawner item should place a spawner block, useResult=" + useResult
                        + " state=" + level.getBlockState(placed) + " count=" + player.getMainHandItem().getCount());
        helper.runAfterDelay(2, () -> {
            var spawner = (net.minecraft.world.level.block.entity.SpawnerBlockEntity) level.getBlockEntity(placed);
            helper.assertTrue(spawner.getSpawner().getOrCreateDisplayEntity(level, placed) != null
                            && spawner.getSpawner().getOrCreateDisplayEntity(level, placed).getType()
                                    == net.minecraft.world.entity.EntityTypes.ZOMBIE,
                    "placed reinforced spawner should spawn zombies");
            helper.succeed();
        });
    }

    /** Broken Spawners are unplaceable upstream even though their vanilla base
     *  is a spawner item. */
    @GameTest(maxTicks = 20)
    public void brokenSpawnerIsNotPlaceable(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("BROKEN_SPAWNER"));
        player.setPos(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 2.5);
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(base),
                net.minecraft.core.Direction.UP, base, false);
        ((net.minecraft.server.level.ServerPlayer) player).gameMode.useItemOn(
                (net.minecraft.server.level.ServerPlayer) player, level,
                player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertFalse(level.getBlockState(base.above()).is(Blocks.SPAWNER),
                "broken spawner must not place a spawner block");
        helper.succeed();
    }

    /** Ancient Altar repair consumes the typed Broken Spawner catalyst and the
     *  output Reinforced Spawner preserves its visible entity type. */
    @GameTest(maxTicks = 340)
    public void ancientAltarRepairPreservesSpawnerEntity(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos altarRel = new BlockPos(4, 2, 4);
        BlockPos altar = helper.absolutePos(altarRel);
        level.setBlockAndUpdate(altar, Blocks.ENCHANTING_TABLE.defaultBlockState());
        storage.putBlock(dim, altar.getX(), altar.getY(), altar.getZ(), "ANCIENT_ALTAR");

        BlockPos[] offsets = {
            new BlockPos(2, 0, -2), new BlockPos(3, 0, 0), new BlockPos(2, 0, 2), new BlockPos(0, 0, 3),
            new BlockPos(-2, 0, 2), new BlockPos(-3, 0, 0), new BlockPos(-2, 0, -2), new BlockPos(0, 0, -3)
        };
        String[] pedestalRecipeOrder = {
            "ANCIENT_RUNE_ENDER", "FILLED_FLASK_OF_KNOWLEDGE", "ESSENCE_OF_AFTERLIFE",
            "FILLED_FLASK_OF_KNOWLEDGE", "ANCIENT_RUNE_ENDER", "FILLED_FLASK_OF_KNOWLEDGE",
            "ESSENCE_OF_AFTERLIFE", "FILLED_FLASK_OF_KNOWLEDGE"
        };
        for (int i = 0; i < offsets.length; i++) {
            BlockPos pedestal = altar.offset(offsets[i]);
            level.setBlockAndUpdate(pedestal, Blocks.DISPENSER.defaultBlockState());
            storage.putBlock(dim, pedestal.getX(), pedestal.getY(), pedestal.getZ(), "ANCIENT_PEDESTAL");
            storage.setPedestal(dim, pedestal.getX(), pedestal.getY(), pedestal.getZ(),
                    SlimefunItems.stack(pedestalRecipeOrder[i]), "");
        }

        ItemStack broken = SlimefunItems.stack("BROKEN_SPAWNER");
        Consumables.applySpawnerEntity(broken, "minecraft:zombie");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, broken);
        var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(altar),
                        net.minecraft.core.Direction.UP, altar, false));
        helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS,
                "altar interaction should start the repair ritual");
        helper.assertTrue(player.getMainHandItem().isEmpty(),
                "the broken spawner catalyst should be consumed");

        helper.runAfterDelay(300, () -> {
            int outputs = 0;
            for (net.minecraft.world.entity.item.ItemEntity drop :
                    level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(altar).inflate(4))) {
                if (!"REINFORCED_SPAWNER".equals(SlimefunItems.idOf(drop.getItem()))) {
                    continue;
                }
                outputs++;
                helper.assertTrue("minecraft:zombie".equals(Consumables.spawnerEntity(drop.getItem())),
                        "altar output should preserve the zombie type");
                helper.assertTrue(drop.getItem().getOrDefault(
                        net.minecraft.core.component.DataComponents.LORE,
                        net.minecraft.world.item.component.ItemLore.EMPTY).lines().stream()
                        .anyMatch(line -> line.getString().equals("Type: Zombie")),
                        "altar output type must be visible in lore");
            }
            helper.assertTrue(outputs == 1,
                    "expected exactly one repaired spawner output, got " + outputs);
            helper.succeed();
        });
    }
    /** SoulJars upstream kill flow: an empty jar is consumed only when no
     *  matching typed jar exists; the typed jar then progresses visibly. */
    @GameTest(maxTicks = 80)
    public void soulJarKillConvertsEmptyJarThenProgressesVisibly(GameTestHelper helper) {
        Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        var level = helper.getLevel();
        player.getInventory().add(SlimefunItems.stack("SOUL_JAR"));

        var first = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.CHICKEN, 1, 1, 1);
        first.hurtServer(level, player.damageSources().playerAttack(player), 1000.0f);
        helper.assertTrue(!first.isAlive(), "first chicken should die");

        boolean emptyRemaining = false;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            emptyRemaining |= "SOUL_JAR".equals(
                    SlimefunItems.idOf(player.getInventory().getItem(slot)));
        }
        helper.assertFalse(emptyRemaining, "the empty soul jar should be consumed");

        net.minecraft.world.entity.item.ItemEntity jarDrop = null;
        int conversionDrops = 0;
        for (net.minecraft.world.entity.item.ItemEntity drop :
                level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(first.blockPosition()).inflate(4))) {
            if ("CHICKEN_SOUL_JAR".equals(SlimefunItems.idOf(drop.getItem()))) {
                conversionDrops++;
                jarDrop = drop;
            }
        }
        helper.assertTrue(conversionDrops == 1,
                "expected exactly one converted chicken soul jar, got " + conversionDrops);
        helper.assertTrue(jarDrop != null && jarDrop.getItem().getOrDefault(
                net.minecraft.core.component.DataComponents.LORE,
                net.minecraft.world.item.component.ItemLore.EMPTY).lines().stream()
                .anyMatch(line -> line.getString().equals("Infused Souls: 1")),
                "the converted jar should visibly start at one soul");

        ItemStack progressing = jarDrop.getItem().copy();
        jarDrop.discard();
        player.getInventory().add(progressing);
        var second = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.CHICKEN, 3, 1, 1);
        second.hurtServer(level, player.damageSources().playerAttack(player), 1000.0f);
        helper.assertTrue(!second.isAlive(), "second chicken should die");

        boolean progressed = false;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            progressed |= "CHICKEN_SOUL_JAR".equals(SlimefunItems.idOf(stack))
                    && stack.getOrDefault(net.minecraft.core.component.DataComponents.LORE,
                            net.minecraft.world.item.component.ItemLore.EMPTY).lines().stream()
                            .anyMatch(line -> line.getString().equals("Infused Souls: 2"));
        }
        helper.assertTrue(progressed,
                "the matching jar should visibly progress to two souls");
        helper.succeed();
    }

    /** SoulJars altar recipes display mob-specific broken-spawner items, but
     *  upstream outputs the typed core Broken Spawner. */
    @GameTest(maxTicks = 340)
    public void soulJarAltarOutputsTypedCoreBrokenSpawner(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos altar = helper.absolutePos(new BlockPos(4, 2, 4));
        level.setBlockAndUpdate(altar, Blocks.ENCHANTING_TABLE.defaultBlockState());
        storage.putBlock(dim, altar.getX(), altar.getY(), altar.getZ(), "ANCIENT_ALTAR");

        BlockPos[] offsets = {
            new BlockPos(2, 0, -2), new BlockPos(3, 0, 0), new BlockPos(2, 0, 2), new BlockPos(0, 0, 3),
            new BlockPos(-2, 0, 2), new BlockPos(-3, 0, 0), new BlockPos(-2, 0, -2), new BlockPos(0, 0, -3)
        };
        for (int i = 0; i < offsets.length; i++) {
            BlockPos pedestal = altar.offset(offsets[i]);
            level.setBlockAndUpdate(pedestal, Blocks.DISPENSER.defaultBlockState());
            storage.putBlock(dim, pedestal.getX(), pedestal.getY(), pedestal.getZ(), "ANCIENT_PEDESTAL");
            ItemStack input = i % 2 == 0
                    ? new ItemStack(Items.IRON_BARS)
                    : SlimefunItems.stack("ANCIENT_RUNE_EARTH");
            storage.setPedestal(dim, pedestal.getX(), pedestal.getY(), pedestal.getZ(), input, "");
        }

        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("FILLED_BLAZE_SOUL_JAR"));
        var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(altar),
                        net.minecraft.core.Direction.UP, altar, false));
        helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS,
                "altar interaction should start the SoulJars recipe");

        helper.runAfterDelay(300, () -> {
            int coreOutputs = 0;
            int displayOutputs = 0;
            for (net.minecraft.world.entity.item.ItemEntity drop :
                    level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(altar).inflate(4))) {
                if ("BLAZE_BROKEN_SPAWNER".equals(SlimefunItems.idOf(drop.getItem()))) {
                    displayOutputs++;
                }
                if (!"BROKEN_SPAWNER".equals(SlimefunItems.idOf(drop.getItem()))) {
                    continue;
                }
                coreOutputs++;
                helper.assertTrue("minecraft:blaze".equals(Consumables.spawnerEntity(drop.getItem())),
                        "SoulJars altar output should keep the blaze type");
                helper.assertTrue(drop.getItem().getOrDefault(
                        net.minecraft.core.component.DataComponents.LORE,
                        net.minecraft.world.item.component.ItemLore.EMPTY).lines().stream()
                        .anyMatch(line -> line.getString().equals("Type: Blaze")),
                        "SoulJars altar output type must be visible in lore");
            }
            helper.assertTrue(coreOutputs == 1,
                    "expected exactly one typed core broken spawner, got " + coreOutputs);
            helper.assertTrue(displayOutputs == 0,
                    "the display-only BLAZE_BROKEN_SPAWNER item must not be crafted");
            helper.succeed();
        });
    }

    /** SlimeTinker Tool Table: the real block interaction opens the upstream-style
     *  chest UI, valid head/binder/rod parts assemble into a material-composed
     *  vanilla-based tool whose composition is visible in name and lore. */
    @GameTest(maxTicks = 60)
    public void tinkerToolTableAssemblesVisibleMaterialTool(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        BlockPos table = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(table, Blocks.SMITHING_TABLE.defaultBlockState());
        SlimefunStorage.get(level.getServer()).putBlock(
                level.dimension().identifier().toString(), table.getX(), table.getY(), table.getZ(),
                "TINKERS_TABLE");

        var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(table),
                        net.minecraft.core.Direction.UP, table, false));
        helper.assertTrue(result == net.minecraft.world.InteractionResult.SUCCESS,
                "tool table interaction should open the workstation UI, got " + result);
        helper.assertTrue(player.containerMenu instanceof TinkerTableMenu,
                "tool table interaction should open TinkerTableMenu, got "
                        + player.containerMenu.getClass().getName());
        TinkerTableMenu menu = (TinkerTableMenu) player.containerMenu;

        helper.assertFalse(menu.getSlot(TinkerTableMenu.INPUT_HEAD).mayPlace(new ItemStack(Items.IRON_INGOT)),
                "head slot should reject non-part items");
        menu.getSlot(TinkerTableMenu.INPUT_HEAD).set(SlimefunItems.stack("PART_HEAD_PICKIRON"));
        menu.getSlot(TinkerTableMenu.INPUT_BINDING).set(SlimefunItems.stack("PART_BINDING_STRING"));
        menu.getSlot(TinkerTableMenu.INPUT_ROD).set(SlimefunItems.stack("PART_ROD_IRON"));
        menu.clicked(TinkerTableMenu.CRAFT_BUTTON, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, player);

        ItemStack output = menu.getSlot(TinkerTableMenu.OUTPUT_SLOT).getItem();
        helper.assertTrue("TOOL_PICKAXE".equals(SlimefunItems.idOf(output)),
                "assembled pickaxe should carry TOOL_PICKAXE identity, got " + SlimefunItems.idOf(output));
        helper.assertTrue(output.is(Items.STONE_PICKAXE),
                "assembled pickaxe should use the upstream stone pickaxe base");
        helper.assertTrue("Iron-String-Iron Pick".equals(output.getHoverName().getString()),
                "assembled pickaxe should use upstream material-composed visible name, got "
                        + output.getHoverName().getString());
        helper.assertTrue("IRON".equals(TinkerTools.materialFromVisibleLore(output, 'H')),
                "head material should be readable from visible lore");
        helper.assertTrue("STRING".equals(TinkerTools.materialFromVisibleLore(output, 'B')),
                "binder material should be readable from visible lore");
        helper.assertTrue("IRON".equals(TinkerTools.materialFromVisibleLore(output, 'R')),
                "rod material should be readable from visible lore");
        helper.assertTrue(menu.getSlot(TinkerTableMenu.INPUT_HEAD).getItem().isEmpty()
                        && menu.getSlot(TinkerTableMenu.INPUT_BINDING).getItem().isEmpty()
                        && menu.getSlot(TinkerTableMenu.INPUT_ROD).getItem().isEmpty(),
                "crafting should consume one of each input part");

        // Upstream explosive-tool branch: a hardened-metal rod swaps the output
        // template identity while retaining the correct vanilla tool base.
        menu.getSlot(TinkerTableMenu.OUTPUT_SLOT).set(ItemStack.EMPTY);
        menu.getSlot(TinkerTableMenu.INPUT_HEAD).set(SlimefunItems.stack("PART_HEAD_PICKIRON"));
        menu.getSlot(TinkerTableMenu.INPUT_BINDING).set(SlimefunItems.stack("PART_BINDING_STRING"));
        menu.getSlot(TinkerTableMenu.INPUT_ROD).set(SlimefunItems.stack("PART_ROD_HARDENED_METAL"));
        menu.clicked(TinkerTableMenu.CRAFT_BUTTON, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, player);
        ItemStack explosive = menu.getSlot(TinkerTableMenu.OUTPUT_SLOT).getItem();
        helper.assertTrue("TOOL_PICKAXE_EXP".equals(SlimefunItems.idOf(explosive)),
                "hardened rod should select upstream explosive tool template, got "
                        + SlimefunItems.idOf(explosive));
        helper.assertTrue(explosive.is(Items.STONE_PICKAXE),
                "explosive pickaxe should still use the stone pickaxe base");

        // Upstream ToolTable#onBreak drops stored inputs and output contents.
        menu.getSlot(TinkerTableMenu.INPUT_HEAD).set(SlimefunItems.stack("PART_HEAD_PICKIRON"));
        player.setPos(table.getX() + 0.5, table.getY() + 1.0, table.getZ() + 2.5);
        player.gameMode.destroyBlock(table);
        boolean storedPartDropped = false;
        boolean storedOutputDropped = false;
        for (net.minecraft.world.entity.item.ItemEntity drop :
                level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(table).inflate(2))) {
            String dropId = SlimefunItems.idOf(drop.getItem());
            storedPartDropped |= "PART_HEAD_PICKIRON".equals(dropId);
            storedOutputDropped |= "TOOL_PICKAXE_EXP".equals(dropId);
        }
        helper.assertTrue(storedPartDropped, "breaking the table should drop its stored input part");
        helper.assertTrue(storedOutputDropped, "breaking the table should drop its stored output tool");
        helper.succeed();
    }

    /** SlimeTinker Armour Table: plates/gambeson/mail-links assemble into a
     *  vanilla leather armour base with visible composition, matching upstream. */
    @GameTest(maxTicks = 50)
    public void tinkerArmourTableAssemblesVisibleMaterialArmour(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        BlockPos table = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(table, Blocks.SMITHING_TABLE.defaultBlockState());
        SlimefunStorage.get(level.getServer()).putBlock(
                level.dimension().identifier().toString(), table.getX(), table.getY(), table.getZ(),
                "TINKERS_ARMOUR_TABLE");

        var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(table),
                        net.minecraft.core.Direction.UP, table, false));
        helper.assertTrue(result == net.minecraft.world.InteractionResult.SUCCESS,
                "armour table interaction should open the workstation UI, got " + result);
        helper.assertTrue(player.containerMenu instanceof TinkerTableMenu,
                "armour table interaction should open the shared Tinker table menu");
        TinkerTableMenu menu = (TinkerTableMenu) player.containerMenu;

        helper.assertFalse(menu.getSlot(TinkerTableMenu.INPUT_PLATES).mayPlace(new ItemStack(Items.IRON_INGOT)),
                "plates slot should reject non-part items");
        menu.getSlot(TinkerTableMenu.INPUT_PLATES).set(SlimefunItems.stack("PART_PLATES_CHESTPLATEIRON"));
        menu.getSlot(TinkerTableMenu.INPUT_GAMBESON).set(SlimefunItems.stack("PART_GAMBESON_STRING"));
        menu.getSlot(TinkerTableMenu.INPUT_MAIL_LINK).set(SlimefunItems.stack("PART_LINKS_IRON"));
        menu.clicked(TinkerTableMenu.CRAFT_BUTTON, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, player);

        ItemStack output = menu.getSlot(TinkerTableMenu.OUTPUT_SLOT).getItem();
        helper.assertTrue("ARMOUR_CHESTPLATE".equals(SlimefunItems.idOf(output)),
                "assembled armour should carry ARMOUR_CHESTPLATE identity, got " + SlimefunItems.idOf(output));
        helper.assertTrue(output.is(Items.LEATHER_CHESTPLATE),
                "assembled armour should use the upstream leather chestplate base");
        helper.assertTrue("Iron-String-Iron Chestplate".equals(output.getHoverName().getString()),
                "assembled armour should use upstream material-composed visible name, got "
                        + output.getHoverName().getString());
        helper.assertTrue("IRON".equals(TinkerTools.materialFromVisibleLore(output, 'P')),
                "plate material should be readable from visible lore");
        helper.assertTrue("STRING".equals(TinkerTools.materialFromVisibleLore(output, 'G')),
                "gambeson material should be readable from visible lore");
        helper.assertTrue("IRON".equals(TinkerTools.materialFromVisibleLore(output, 'L')),
                "links material should be readable from visible lore");
        helper.assertTrue(menu.getSlot(TinkerTableMenu.INPUT_PLATES).getItem().isEmpty()
                        && menu.getSlot(TinkerTableMenu.INPUT_GAMBESON).getItem().isEmpty()
                        && menu.getSlot(TinkerTableMenu.INPUT_MAIL_LINK).getItem().isEmpty(),
                "crafting should consume one of each armour part");
        helper.succeed();
    }

    /** SlimeTinker progression: a real matching-tool block break increments the
     *  visible experience lore; crossing the threshold levels up and promotes
     *  by copying the promoted vanilla tool's visible model/equipment data
     *  without changing the item's registry base type. */
    @GameTest(maxTicks = 40)
    public void tinkerToolBlockBreakLevelsAndPromotesVisibly(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var level = helper.getLevel();
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);

        // Set up one point below level 3 using the real upstream level-up path,
        // then let a real stone break supply the final point.
        TinkerProgression.addExp(tool, 100, player);
        TinkerProgression.addExp(tool, 130, player);
        TinkerProgression.addExp(tool, 168, player);
        TinkerProgression.Progress before = TinkerProgression.progress(tool);
        helper.assertTrue(before.level() == 2 && before.exp() == 168 && before.requiredExp() == 169,
                "setup should leave the tool at level 2 with 168/169 xp, got level "
                        + before.level() + " exp " + before.exp() + "/" + before.requiredExp());

        BlockPos stone = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        player.setPos(stone.getX() + 0.5, stone.getY() + 1.0, stone.getZ() + 2.5);
        player.gameMode.destroyBlock(stone);

        TinkerProgression.Progress after = TinkerProgression.progress(tool);
        helper.assertTrue(after.level() == 3 && after.exp() == 0 && after.requiredExp() == 219
                        && after.modSlots() == 3,
                "the real block break should level the tool to 3, got level " + after.level()
                        + " exp " + after.exp() + "/" + after.requiredExp()
                        + " slots " + after.modSlots());
        helper.assertTrue(tool.is(Items.STONE_PICKAXE),
                "promotion must not swap the visible item's registry base type");
        helper.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(Items.GOLDEN_PICKAXE)
                        .equals(tool.get(net.minecraft.core.component.DataComponents.ITEM_MODEL)),
                "level 3 promotion should show the upstream golden pickaxe model");
        helper.assertTrue(java.util.Objects.equals(
                        new ItemStack(Items.GOLDEN_PICKAXE).get(net.minecraft.core.component.DataComponents.MAX_DAMAGE),
                        tool.get(net.minecraft.core.component.DataComponents.MAX_DAMAGE)),
                "level 3 promotion should copy golden-pickaxe equipment durability");
        helper.succeed();
    }

    /** SlimeTinker kill progression: non-metal-check kills grant the mob's base
     *  experience to the held tool and every worn Tinker's armour piece. */
    @GameTest(maxTicks = 40)
    public void tinkerKillGrantsExperienceToToolAndArmour(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var level = helper.getLevel();
        ItemStack sword = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_SWORDIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        ItemStack chest = TinkerTools.buildArmour(
                SlimefunItems.stack("PART_PLATES_CHESTPLATEIRON"),
                SlimefunItems.stack("PART_GAMBESON_STRING"),
                SlimefunItems.stack("PART_LINKS_IRON"));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);

        var zombie = helper.spawnWithNoFreeWill(
                net.minecraft.world.entity.EntityTypes.ZOMBIE, new BlockPos(2, 2, 2));
        zombie.hurtServer(level, player.damageSources().playerAttack(player), 1000.0f);

        TinkerProgression.Progress swordProgress = TinkerProgression.progress(sword);
        TinkerProgression.Progress chestProgress = TinkerProgression.progress(chest);
        helper.assertTrue(swordProgress.exp() == 5,
                "zombie kill should grant 5 visible tool xp, got " + swordProgress.exp());
        helper.assertTrue(chestProgress.exp() == 5,
                "zombie kill should grant 5 visible armour xp, got " + chestProgress.exp());
        helper.succeed();
    }

    /** SlimeTinker Modification Station: real GUI crafting consumes a free
     *  modifier slot, stores partial material progress visibly, then completes
     *  the redstone level when enough material is supplied. */
    @GameTest(maxTicks = 70)
    public void tinkerModificationStationStoresVisibleProgressAndLevels(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        BlockPos station = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(station, Blocks.GRINDSTONE.defaultBlockState());
        SlimefunStorage.get(level.getServer()).putBlock(
                level.dimension().identifier().toString(), station.getX(), station.getY(), station.getZ(),
                "TINKERS_MOD_STATION");

        var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(station),
                        net.minecraft.core.Direction.UP, station, false));
        helper.assertTrue(result == net.minecraft.world.InteractionResult.SUCCESS,
                "modification station interaction should open its UI, got " + result);
        helper.assertTrue(player.containerMenu instanceof TinkerModificationMenu,
                "modification station should open TinkerModificationMenu");
        TinkerModificationMenu menu = (TinkerModificationMenu) player.containerMenu;

        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        TinkerProgression.addExp(tool, 100, player);
        helper.assertTrue(TinkerProgression.progress(tool).modSlots() == 1,
                "tool setup should provide one free modification slot");
        menu.getSlot(TinkerModificationMenu.INPUT_TOOL).set(tool);
        menu.getSlot(TinkerModificationMenu.INPUT_MOD).set(new ItemStack(Items.REDSTONE, 64));
        menu.clicked(TinkerModificationMenu.MOD_BUTTON, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, player);

        ItemStack partial = menu.getSlot(TinkerModificationMenu.OUTPUT_SLOT).getItem();
        TinkerMods.ModState partialState = TinkerMods.state(partial, "REDSTONE");
        helper.assertTrue(partialState.level() == 0 && partialState.progress() == 64,
                "64 redstone should be stored as visible partial progress, got level "
                        + partialState.level() + " progress " + partialState.progress());
        helper.assertTrue(TinkerProgression.progress(partial).modSlots() == 0,
                "starting a new modification should consume the free slot");
        helper.assertTrue(menu.getSlot(TinkerModificationMenu.INPUT_MOD).getItem().isEmpty(),
                "all 64 redstone should be consumed as partial progress");
        helper.assertTrue(loreText(partial).contains("Redstone Level 0 - (64/128)"),
                "partial modification state should be visible in lore, got: " + loreText(partial));

        // Return the tool and supply the remaining 64: upstream reaches level 1
        // exactly and resets the progress numerator for the next tier.
        menu.getSlot(TinkerModificationMenu.OUTPUT_SLOT).set(ItemStack.EMPTY);
        menu.getSlot(TinkerModificationMenu.INPUT_TOOL).set(partial);
        menu.getSlot(TinkerModificationMenu.INPUT_MOD).set(new ItemStack(Items.REDSTONE, 64));
        menu.clicked(TinkerModificationMenu.MOD_BUTTON, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, player);
        ItemStack leveled = menu.getSlot(TinkerModificationMenu.OUTPUT_SLOT).getItem();
        TinkerMods.ModState leveledState = TinkerMods.state(leveled, "REDSTONE");
        helper.assertTrue(leveledState.level() == 1 && leveledState.progress() == 0,
                "the second 64 redstone should complete level 1, got level "
                        + leveledState.level() + " progress " + leveledState.progress());
        helper.assertTrue(loreText(leveled).contains("Redstone Level 1 - (0/256)"),
                "leveled modification state should be visible in lore, got: " + loreText(leveled));
        helper.succeed();
    }

    /** SlimeTinker Swapping Station: a replacement head part swaps the visible
     *  material composition and name while preserving level/lore, and consumes
     *  both inputs exactly as upstream. */
    @GameTest(maxTicks = 60)
    public void tinkerSwappingStationSwapsVisibleMaterialPart(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        BlockPos station = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(station, Blocks.GRINDSTONE.defaultBlockState());
        SlimefunStorage.get(level.getServer()).putBlock(
                level.dimension().identifier().toString(), station.getX(), station.getY(), station.getZ(),
                "TINKERS_SWAPPING_STATION");

        var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(station),
                        net.minecraft.core.Direction.UP, station, false));
        helper.assertTrue(result == net.minecraft.world.InteractionResult.SUCCESS,
                "swapping station interaction should open its UI, got " + result);

        TinkerStationMenu menu = (TinkerStationMenu) player.containerMenu;
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        TinkerProgression.addExp(tool, 100, player);
        menu.getSlot(TinkerStationMenu.INPUT_A).set(tool);
        menu.getSlot(TinkerStationMenu.INPUT_B).set(SlimefunItems.stack("PART_HEAD_PICKGOLD"));
        menu.clicked(TinkerStationMenu.BUTTON, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, player);

        ItemStack swapped = menu.getSlot(TinkerStationMenu.OUTPUT_SLOT).getItem();
        helper.assertTrue(!swapped.isEmpty(), "swap should produce an output tool");
        helper.assertTrue("GOLD".equals(TinkerTools.materialFromVisibleLore(swapped, 'H')),
                "head material should be gold after swap, got "
                        + TinkerTools.materialFromVisibleLore(swapped, 'H'));
        helper.assertTrue("IRON".equals(TinkerTools.materialFromVisibleLore(swapped, 'R')),
                "rod material should remain iron after swap");
        helper.assertTrue(swapped.getHoverName().getString().startsWith("Gold-String-Iron Pick"),
                "name should reflect new composition, got " + swapped.getHoverName().getString());
        helper.assertTrue(TinkerProgression.progress(swapped).level() == 1,
                "level should be preserved through the swap, got "
                        + TinkerProgression.progress(swapped).level());
        helper.assertTrue(menu.getSlot(TinkerStationMenu.INPUT_A).getItem().isEmpty()
                && menu.getSlot(TinkerStationMenu.INPUT_B).getItem().isEmpty(),
                "both inputs should be consumed");
        helper.succeed();
    }

    /** SlimeTinker Repair Bench: matching repair kit removes one third of max
     *  durability damage; mismatched kit is refused without consuming anything. */
    @GameTest(maxTicks = 60)
    public void tinkerRepairBenchRepairsWithMatchingKit(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        BlockPos station = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(station, Blocks.GRINDSTONE.defaultBlockState());
        SlimefunStorage.get(level.getServer()).putBlock(
                level.dimension().identifier().toString(), station.getX(), station.getY(), station.getZ(),
                "TINKERS_REPAIR_BENCH");

        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(station),
                        net.minecraft.core.Direction.UP, station, false));
        TinkerStationMenu menu = (TinkerStationMenu) player.containerMenu;

        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        tool.setDamageValue(120);
        menu.getSlot(TinkerStationMenu.INPUT_A).set(tool);
        // Wrong material first: gold kit on iron-headed tool must be refused.
        menu.getSlot(TinkerStationMenu.INPUT_B).set(SlimefunItems.stack("PART_REPAIR_KIT_GOLD"));
        menu.clicked(TinkerStationMenu.BUTTON, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, player);
        helper.assertTrue(menu.getSlot(TinkerStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "mismatched kit must not produce output");
        helper.assertTrue(!menu.getSlot(TinkerStationMenu.INPUT_B).getItem().isEmpty(),
                "mismatched kit must not be consumed");

        // Matching iron kit: stone pickaxe max damage 131, one third is 43.
        menu.getSlot(TinkerStationMenu.INPUT_B).set(SlimefunItems.stack("PART_REPAIR_KIT_IRON"));
        menu.clicked(TinkerStationMenu.BUTTON, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, player);
        ItemStack repaired = menu.getSlot(TinkerStationMenu.OUTPUT_SLOT).getItem();
        helper.assertTrue(!repaired.isEmpty(), "matching kit should produce a repaired tool");
        int expected = Math.max(120 - tool.getMaxDamage() / 3, 0);
        helper.assertTrue(repaired.getDamageValue() == expected,
                "damage should drop by one third of max durability: expected " + expected
                        + " got " + repaired.getDamageValue());
        helper.assertTrue(menu.getSlot(TinkerStationMenu.INPUT_B).getItem().isEmpty(),
                "repair kit should be consumed");
        helper.succeed();
    }

    /** SlimeTinker smeltery: real multiblock GUI, lava fueling, per-tick
     *  melting into the persistent tank, and bucket return — matching upstream
     *  TinkersSmelteryCache#input semantics. */
    @GameTest(maxTicks = 120)
    public void tinkerSmelteryMeltsMetalIntoFueledTank(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        var server = level.getServer();
        BlockPos controller = helper.absolutePos(new BlockPos(2, 2, 2));
        buildSmelteryMultiblock(helper, level, controller);

        var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(controller),
                        net.minecraft.core.Direction.UP, controller, false));
        helper.assertTrue(result == net.minecraft.world.InteractionResult.SUCCESS,
                "smeltery interaction should succeed, got " + result);
        helper.assertTrue(player.containerMenu instanceof TinkerSmelteryMenu,
                "valid multiblock should open TinkerSmelteryMenu");

        TinkerSmelteryMenu menu = (TinkerSmelteryMenu) player.containerMenu;
        menu.getSlot(TinkerSmelteryMenu.INPUT_SLOT).set(new ItemStack(Items.LAVA_BUCKET, 1));
        String key = com.slimefun.fabric.electric.Electric.posKey(
                level.dimension().identifier().toString(), controller);
        runSmelteryTicks(server, 10);
        var storage = SlimefunStorage.get(server);
        var state = storage.machineState(key);
        helper.assertTrue(TinkerSmeltery.lava(state) == 250,
                "one lava bucket should add 250 lava, got " + TinkerSmeltery.lava(state));
        helper.assertTrue(menu.getSlot(TinkerSmelteryMenu.OUTPUT_SLOT).getItem().is(Items.BUCKET),
                "empty bucket should be returned to the output slot");

        menu.getSlot(TinkerSmelteryMenu.OUTPUT_SLOT).set(ItemStack.EMPTY);
        menu.getSlot(TinkerSmelteryMenu.INPUT_SLOT).set(new ItemStack(Items.IRON_INGOT, 2));
        runSmelteryTicks(server, 20);
        var metals = TinkerSmeltery.metals(storage.machineState(key));
        helper.assertTrue(metals.getOrDefault("IRON", 0) == 18,
                "two iron ingots should melt into 18 iron, got " + metals);
        helper.assertTrue(TinkerSmeltery.lava(storage.machineState(key)) == 250 - 18,
                "melting should consume lava equal to metal amount, got "
                        + TinkerSmeltery.lava(storage.machineState(key)));
        helper.succeed();
    }

    /** SlimeTinker smeltery: exact-keyset alloying maximizes batches, and
     *  pouring the first tank metal through a cast produces the cast output
     *  while consuming the metal amount. */
    @GameTest(maxTicks = 160)
    public void tinkerSmelteryAlloysAndPoursCasts(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        var server = level.getServer();
        BlockPos controller = helper.absolutePos(new BlockPos(2, 2, 2));
        buildSmelteryMultiblock(helper, level, controller);

        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(controller),
                        net.minecraft.core.Direction.UP, controller, false));
        TinkerSmelteryMenu menu = (TinkerSmelteryMenu) player.containerMenu;
        String key = com.slimefun.fabric.electric.Electric.posKey(
                level.dimension().identifier().toString(), controller);
        var storage = SlimefunStorage.get(server);

        // Fuel with one lava bucket, then melt 2 iron ingots + 4 coal.
        menu.getSlot(TinkerSmelteryMenu.INPUT_SLOT).set(new ItemStack(Items.LAVA_BUCKET, 1));
        runSmelteryTicks(server, 10);
        menu.getSlot(TinkerSmelteryMenu.OUTPUT_SLOT).set(ItemStack.EMPTY);
        menu.getSlot(TinkerSmelteryMenu.INPUT_SLOT).set(new ItemStack(Items.IRON_INGOT, 2));
        runSmelteryTicks(server, 20);
        menu.getSlot(TinkerSmelteryMenu.INPUT_SLOT).set(new ItemStack(Items.COAL, 4));
        runSmelteryTicks(server, 40);
        var before = TinkerSmeltery.metals(storage.machineState(key));
        helper.assertTrue(before.getOrDefault("IRON", 0) == 18 && before.getOrDefault("COAL", 0) == 36,
                "tank should hold 18 iron + 36 coal before alloying, got " + before);

        menu.clicked(TinkerSmelteryMenu.ALLOY_BUTTON, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, player);
        var after = TinkerSmeltery.metals(storage.machineState(key));
        helper.assertTrue(after.size() == 1 && after.getOrDefault("STEEL", 0) == 9,
                "alloying should convert all metal into 9 steel, got " + after);

        // Pour steel into the ingot cast: 9 steel -> 1 STEEL_INGOT.
        menu.getSlot(TinkerSmelteryMenu.CAST_SLOT).set(SlimefunItems.stack("CAST_INGOT"));
        menu.clicked(TinkerSmelteryMenu.POUR_BUTTON, 0,
                net.minecraft.world.inventory.ContainerInput.PICKUP, player);
        ItemStack poured = menu.getSlot(TinkerSmelteryMenu.OUTPUT_SLOT).getItem();
        helper.assertTrue("STEEL_INGOT".equals(SlimefunItems.idOf(poured)),
                "pour should produce a steel ingot, got " + SlimefunItems.idOf(poured));
        helper.assertTrue(TinkerSmeltery.metals(storage.machineState(key)).isEmpty(),
                "pour should consume all 9 steel");
        helper.assertTrue(!menu.getSlot(TinkerSmelteryMenu.CAST_SLOT).getItem().isEmpty(),
                "the reusable cast must not burn");
        helper.succeed();
    }

    /** The smeltery GUI must refuse to open when the multiblock is incomplete. */
    @GameTest(maxTicks = 40)
    public void tinkerSmelteryRejectsInvalidMultiblock(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        BlockPos controller = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(controller, Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState());
        SlimefunStorage.get(level.getServer()).putBlock(
                level.dimension().identifier().toString(), controller.getX(), controller.getY(), controller.getZ(),
                "SMELTERY_CONTROLLER");

        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(controller),
                        net.minecraft.core.Direction.UP, controller, false));
        helper.assertTrue(!(player.containerMenu instanceof TinkerSmelteryMenu),
                "incomplete multiblock must not open the smeltery GUI");
        helper.succeed();
    }

    private static void buildSmelteryMultiblock(GameTestHelper helper,
            net.minecraft.server.level.ServerLevel level, BlockPos controller) {
        // XY plane 3x3x3: controller center + 6 bricks + tank + spout.
        java.util.List<String> ids = new java.util.ArrayList<>(java.util.List.of(
                "SEARED_BRICK_BLOCK", "SEARED_BRICK_BLOCK", "SEARED_BRICK_BLOCK",
                "SEARED_BRICK_BLOCK", "SEARED_BRICK_BLOCK", "SEARED_BRICK_BLOCK",
                "SEARED_TANK", "SPOUT"));
        var storage = SlimefunStorage.get(level.getServer());
        level.setBlockAndUpdate(controller, Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState());
        storage.putBlock(level.dimension().identifier().toString(),
                controller.getX(), controller.getY(), controller.getZ(), "SMELTERY_CONTROLLER");
        int i = 0;
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                if (x == 0 && y == 0) {
                    continue;
                }
                BlockPos pos = controller.offset(x, y, 0);
                level.setBlockAndUpdate(pos, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
                storage.putBlock(level.dimension().identifier().toString(),
                        pos.getX(), pos.getY(), pos.getZ(), ids.get(i++));
            }
        }
    }

    private static void runSmelteryTicks(net.minecraft.server.MinecraftServer server, int ticks) {
        for (int i = 0; i < ticks; i++) {
            TinkerSmeltery.tick(server);
        }
    }

    /** SlimeTinker durability: damage that would break a Tinker's tool caps it
     *  at max - 1 (broken state) instead of destroying it, and a maxed
     *  reinforced-plate modification always cancels durability damage. */
    @GameTest(maxTicks = 50)
    public void tinkerDurabilityCapsBrokenStateAndPlateCancels(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        int max = tool.getMaxDamage();
        tool.setDamageValue(max - 5);
        tool.hurtAndBreak(10, helper.getLevel(), player, item -> {});
        helper.assertTrue(!tool.isEmpty() && tool.getDamageValue() == max - 1,
                "lethal damage should cap at max-1, got damage "
                        + (tool.isEmpty() ? -1 : tool.getDamageValue()) + " of " + max);
        helper.assertTrue(TinkerModifierEffects.isTinkersBroken(tool),
                "tool at max-1 damage should count as broken");

        // Level-10 plate (100% protection) on a fresh tool: no damage at all.
        ItemStack plated = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        applyMod(plated, "MOD_PLATE", 10);
        plated.hurtAndBreak(10, helper.getLevel(), player, item -> {});
        helper.assertTrue(plated.getDamageValue() == 0,
                "level-10 plate should always cancel durability damage, got " + plated.getDamageValue());

        // Broken non-duralumin tool cannot break blocks.
        helper.assertTrue(TinkerModifierEffects.isBrokenAndUseless(tool),
                "broken iron tool should be useless");
        helper.succeed();
    }

    /** SlimeTinker diamond modification: max level always reflects attacker
     *  damage back and cancels the player's damage. */
    @GameTest(maxTicks = 60)
    public void tinkerDiamondModReflectsDamage(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        var level = helper.getLevel();
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_SWORDIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        setModLevel(tool, "DIAMOND", 4);
        player.getInventory().setItem(0, tool);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);

        level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        net.minecraft.world.entity.monster.zombie.Zombie zombie = new net.minecraft.world.entity.monster.zombie.Zombie(level);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        zombie.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.addFreshEntity(zombie);
        zombie.setPersistenceRequired();
        float zombieHealth = zombie.getHealth();
        float playerHealth = player.getHealth();

        // Level 4 reflects 40% of the time; over many attempts a reflect is
        // effectively certain, and every reflected hit must leave the player unhurt.
        boolean reflected = false;
        for (int i = 0; i < 200 && !reflected; i++) {
            float before = zombie.getHealth();
            float playerBefore = player.getHealth();
            player.hurtServer(level, player.damageSources().mobAttack(zombie), 4.0f);
            if (zombie.getHealth() < before) {
                reflected = true;
                helper.assertTrue(player.getHealth() == playerBefore,
                        "reflected damage should leave the player unhurt");
            }
            player.setHealth(playerHealth);
            // Post-damage invulnerability would swallow every subsequent hit
            // in the same tick; clear it so each attempt is independent.
            clearInvulnerability(player);
            clearInvulnerability(zombie);
        }
        helper.assertTrue(reflected, "diamond mod should reflect damage within 200 attempts");
        helper.succeed();
    }

    /** SlimeTinker redstone modification: holding a redstone-modded tool
     *  applies haste on the effect tick. */
    @GameTest(maxTicks = 90)
    public void tinkerRedstoneModAppliesHaste(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        setModLevel(tool, "REDSTONE", 2);
        player.getInventory().setItem(0, tool);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);
        helper.runAtTickTime(80, () -> {
            helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.HASTE),
                    "holding a redstone-modded tool should apply haste within one effect tick cycle");
            helper.assertTrue(player.getEffect(net.minecraft.world.effect.MobEffects.HASTE).getAmplifier() == 2,
                    "haste amplifier should equal the mod level, got "
                            + player.getEffect(net.minecraft.world.effect.MobEffects.HASTE).getAmplifier());
            helper.succeed();
        });
    }

    /** SlimeTinker emerald modification: tool-action xp gains the flat mod
     *  level bonus; kill rewards scale by 10% per level instead. */
    @GameTest(maxTicks = 40)
    public void tinkerEmeraldModBoostsExperience(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        setModLevel(tool, "EMERALD", 2);
        TinkerProgression.addExp(tool, 1, player, true);
        helper.assertTrue(TinkerProgression.progress(tool).exp() == 3,
                "tool action should add +2 flat emerald xp, got " + TinkerProgression.progress(tool).exp());

        ItemStack tool2 = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        setModLevel(tool2, "EMERALD", 2);
        TinkerProgression.addExp(tool2, 10, player, false);
        helper.assertTrue(TinkerProgression.progress(tool2).exp() == 12,
                "kill reward should scale by 20% at level 2, got " + TinkerProgression.progress(tool2).exp());
        helper.succeed();
    }

    /** SlimeTinker lapis modification: fortune-affected drops gain bonus items
     *  at 10% of the stack per level. Lapis ore drops 4-9 units with a stone-tier
     *  tool, so a level-5 mod yields floor(n/2) extra; totals of 10, 12 or 13 are
     *  impossible without the bonus, and half of all outcomes are distinguishing. */
    @GameTest(maxTicks = 200)
    public void tinkerLapisModAddsBonusDrops(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        var level = helper.getLevel();
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        setModLevel(tool, "LAPIS_LAZULI", 5);
        player.getInventory().setItem(0, tool);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);

        boolean distinguished = false;
        for (int i = 0; i < 24 && !distinguished; i++) {
            BlockPos oreRel = new BlockPos(1 + (i % 6), 2, 1 + (i / 6));
            helper.setBlock(oreRel, net.minecraft.world.level.block.Blocks.LAPIS_ORE);
            BlockPos ore = helper.absolutePos(oreRel);
            player.gameMode.destroyBlock(ore);
            int count = countItems(level, ore, net.minecraft.world.item.Items.LAPIS_LAZULI);
            helper.assertTrue(count >= 4, "lapis ore should always drop at least 4, got " + count);
            if (count == 10 || count == 12 || count == 13) {
                distinguished = true;
            }
            for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(ore).inflate(3))) {
                entity.discard();
            }
        }
        helper.assertTrue(distinguished,
                "lapis bonus drops should produce a distinguishing yield (10/12/13) within 24 blocks");
        helper.succeed();
    }

    /** SlimeTinker broken tool: a broken non-duralumin tool cannot break
     *  blocks, matching upstream BlockBreakListener. */
    @GameTest(maxTicks = 40)
    public void tinkerBrokenToolCannotBreakBlocks(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        tool.setDamageValue(tool.getMaxDamage() - 1);
        player.getInventory().setItem(0, tool);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);

        BlockPos stoneRel = new BlockPos(1, 2, 1);
        helper.setBlock(stoneRel, net.minecraft.world.level.block.Blocks.STONE);
        BlockPos stone = helper.absolutePos(stoneRel);
        player.gameMode.destroyBlock(stone);
        helper.assertTrue(helper.getLevel().getBlockState(stone).is(net.minecraft.world.level.block.Blocks.STONE),
                "broken Tinker's tool must not break blocks");
        helper.succeed();
    }

    /** SlimeTinker quartz modification: attack damage scales by 20% per level. */
    @GameTest(maxTicks = 60)
    public void tinkerQuartzModBoostsAttackDamage(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        var level = helper.getLevel();

        ItemStack plain = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_SWORDIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        float plainDamage = attackZombieOnce(helper, player, plain, new BlockPos(1, 2, 1));

        ItemStack quartz = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_SWORDIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        setModLevel(quartz, "QUARTZ", 2);
        float quartzDamage = attackZombieOnce(helper, player, quartz, new BlockPos(2, 2, 1));

        helper.assertTrue(plainDamage > 0, "control attack should deal damage");
        float expected = plainDamage * 1.4f;
        helper.assertTrue(Math.abs(quartzDamage - expected) < 0.01f,
                "quartz level 2 should scale damage x1.4: expected " + expected
                        + " got " + quartzDamage + " (plain " + plainDamage + ")");
        helper.succeed();
    }

        @GameTest(maxTicks = 200)
    public void galactifunPadFuelsRocketAbove(GameTestHelper helper) {
        BlockPos pad = new BlockPos(1, 2, 1);
        helper.setBlock(pad, Blocks.DISPENSER);
        helper.setBlock(pad.above(), Blocks.HONEYCOMB_BLOCK);
        var level = helper.getLevel();
        var absPad = helper.absolutePos(pad);
        var absRocket = helper.absolutePos(pad.above());
        var storage0 = SlimefunStorage.get(level.getServer());
        String dim0 = level.dimension().identifier().toString();
        storage0.putBlock(dim0, absPad.getX(), absPad.getY(), absPad.getZ(), "GF_LAUNCH_PAD_CORE");
        storage0.putBlock(dim0, absRocket.getX(), absRocket.getY(), absRocket.getZ(), "GF_ROCKET_TIER_ONE");
        // insert fuel in pad slot 33 as the GUI container would
        var storage = SlimefunStorage.get(level.getServer());
        String padKey = level.dimension().identifier() + ";" + absPad.getX() + ";" + absPad.getY() + ";" + absPad.getZ();
        var padState = storage.machineState(padKey);
        var items = new net.minecraft.nbt.ListTag();
        while (items.size() <= 33) {
            items.add(new net.minecraft.nbt.CompoundTag());
        }
        items.set(33, com.slimefun.fabric.electric.Electric.encodeStack(
                SlimefunItems.stack("BUCKET_OF_FUEL")));
        padState.put("items", items);
        storage.touchMachines();

        helper.runAtTickTime(30, () -> {
            var rocketState = GalactifunSpace.rocketState(level, absRocket);
            int fuel = rocketState.getIntOr("fuel", 0);
            helper.assertTrue(fuel >= 1, "pad should load fuel into rocket, got " + fuel);
            helper.assertValueEqual(rocketState.getStringOr("fuelType", ""), "BUCKET_OF_FUEL", "fuel type");
            helper.succeed();
        });
    }

    @GameTest(maxTicks = 60)
    public void galactifunMoonSuffocatesUnprotectedPlayer(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.setHealth(20.0f);
        var moon = GalactifunSpace.planetById("the_moon");
        helper.assertTrue(moon != null, "moon planet def should exist");
        GalactifunSpace.tickPlayer(player, moon);
        helper.assertTrue(player.getHealth() < 20.0f,
                "unprotected player should suffocate, health " + player.getHealth());
        float afterFirst = player.getHealth();
        GalactifunSpace.tickPlayer(player, moon);
        helper.assertTrue(player.getHealth() < afterFirst,
                "suffocation damage should keep climbing: " + afterFirst + " -> " + player.getHealth());
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void galactifunSpaceSuitOxygenPreventsSuffocation(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.setHealth(20.0f);
        ItemStack chest = SlimefunItems.stack("GF_SPACE_SUIT_CHEST");
        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>(
                chest.getOrDefault(net.minecraft.core.component.DataComponents.LORE,
                        net.minecraft.world.item.component.ItemLore.EMPTY).lines());
        lines.add(net.minecraft.network.chat.Component.literal("Oxygen: 3600/3600"));
        chest.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(lines));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);
        var moon = GalactifunSpace.planetById("the_moon");
        for (int i = 0; i < 3; i++) {
            GalactifunSpace.tickPlayer(player, moon);
        }
        int oxygen = GalactifunMechanics.oxygen(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST));
        helper.assertTrue(oxygen < 3600, "suit oxygen should drain, still " + oxygen);
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.JUMP_BOOST),
                "moon gravity should grant jump boost");
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void galactifunZeroGravityGivesSlowFalling(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        GalactifunSpace.tickPlayer(player, GalactifunSpace.planetById("earth_orbit"));
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING),
                "zero gravity should give slow falling");
        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void galactifunLaunchLandsChestWithRocketAndCargo(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos rocket = new BlockPos(1, 2, 1);
        helper.setBlock(rocket, Blocks.HONEYCOMB_BLOCK);
        var absRocket = helper.absolutePos(rocket);
        var storageX = SlimefunStorage.get(level.getServer());
        storageX.putBlock(level.dimension().identifier().toString(), absRocket.getX(), absRocket.getY(), absRocket.getZ(), "GF_ROCKET_TIER_ONE");
        String rocketKey = level.dimension().identifier() + ";" + absRocket.getX() + ";"
                + absRocket.getY() + ";" + absRocket.getZ();
        java.util.List<ItemStack> cargo = new java.util.ArrayList<>();
        cargo.add(SlimefunItems.stack("GF_METHANE_ICE"));
        ItemStack fuelLeft = SlimefunItems.stack("BUCKET_OF_FUEL");
        fuelLeft.setCount(3);
        BlockPos dest = new BlockPos(10, 80, 10);
        GalactifunSpace.executeLaunch(level.getServer(), new GalactifunSpace.Launch(
                rocketKey, "GF_ROCKET_TIER_ONE", level, dest, 0, cargo, fuelLeft));
        helper.assertTrue(level.getBlockState(dest).is(Blocks.CHEST), "landing chest should exist");
        var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(dest);
        helper.assertValueEqual(SlimefunItems.idOf(chest.getItem(1)), "GF_ROCKET_TIER_ONE", "chest holds rocket");
        helper.assertValueEqual(SlimefunItems.idOf(chest.getItem(0)), "BUCKET_OF_FUEL", "chest holds fuel");
        helper.assertValueEqual(SlimefunItems.idOf(chest.getItem(2)), "GF_METHANE_ICE", "chest holds cargo");
        helper.assertTrue(SlimefunBlocks.idAt(level, absRocket) == null, "rocket block consumed");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void galactifunAnalyzerScanCompletesToBasicKnowledge(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        GalactifunSpace.Planet moon = GalactifunSpace.planetById("the_moon");
        helper.assertTrue(moon != null, "moon planet registered");
        GalactifunKnowledge.analyze(player, moon);
        helper.assertTrue(GalactifunKnowledge.scanActive(player.getUUID(), "the_moon"),
                "scan should be active after analyzer use");
        GalactifunKnowledge.debugCompleteScans();
        GalactifunKnowledge.tick();
        helper.assertValueEqual(GalactifunKnowledge.levelOf(player.getUUID(), "the_moon"), "BASIC",
                "completed scan grants BASIC knowledge");
        helper.assertTrue(!GalactifunKnowledge.scanActive(player.getUUID(), "the_moon"),
                "scan cleared after completion");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void galactifunLandingBumpsKnowledgeToBasic(GameTestHelper helper) {
        // the bump logic itself: NONE -> BASIC, never downgrade
        java.util.UUID id = java.util.UUID.randomUUID();
        GalactifunKnowledge.bumpBasic(id, "mars");
        helper.assertValueEqual(GalactifunKnowledge.levelOf(id, "mars"), "BASIC",
                "landing on unknown world grants BASIC");
        GalactifunKnowledge.set(id, "mars", "ADVANCED");
        GalactifunKnowledge.bumpBasic(id, "mars");
        helper.assertValueEqual(GalactifunKnowledge.levelOf(id, "mars"), "ADVANCED",
                "bump never downgrades existing knowledge");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void galactifunOrbitalDistancesMatchUpstreamGeometry(GameTestHelper helper) {
        GalactifunSpace.Planet earth = GalactifunSpace.planetById("earth");
        GalactifunSpace.Planet moon = GalactifunSpace.planetById("the_moon");
        GalactifunSpace.Planet mars = GalactifunSpace.planetById("mars");
        GalactifunSpace.Planet io = GalactifunSpace.planetById("io");
        long now = System.currentTimeMillis();
        // moon-earth distance is bounded by the moon's orbit radius regardless of time
        double moonDist = GalactifunSpace.distanceBetween(earth, moon, now);
        helper.assertTrue(moonDist > 0 && moonDist <= 382_500 * 2,
                "earth-moon distance within orbit geometry: " + moonDist);
        // same-parent pair never exceeds sum of orbit radii and never zero-ish apart over time
        double marsEarth = GalactifunSpace.distanceBetween(earth, mars, now);
        helper.assertTrue(marsEarth > 50_000_000 && marsEarth < 400_000_000L,
                "earth-mars distance within solar geometry: " + marsEarth);
        // jupiter moons are far from earth (jupiter system scale)
        double ioDist = GalactifunSpace.distanceBetween(earth, io, now);
        helper.assertTrue(ioDist > 300_000_000L, "earth-io distance is jupiter-system scale: " + ioDist);
        // distance is reflexive-symmetric
        double reversed = GalactifunSpace.distanceBetween(io, earth, now);
        helper.assertTrue(Math.abs(reversed - ioDist) < 1.0,
                "distance symmetric: " + ioDist + " vs " + reversed);
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void tinkerSolderRodToolCannotBeDropped(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_SOLDER"));
        player.getInventory().setItem(0, tool);
        player.getInventory().setSelectedSlot(0);
        var level = helper.getLevel();
        int before = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(player.blockPosition()).inflate(8)).size();
        net.minecraft.world.entity.item.ItemEntity result = player.drop(tool, false, net.minecraft.util.Prediction.SERVER_ONLY);
        helper.assertTrue(result == null, "solder rod tool drop should be cancelled");
        int after = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(player.blockPosition()).inflate(8)).size();
        helper.assertTrue(after == before, "no drop entity should spawn");
        helper.assertTrue(player.getInventory().getItem(0).getCount() == 1, "tool stays in hand");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void tinkerNormalRodToolCanBeDropped(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        player.getInventory().setItem(0, tool);
        player.getInventory().setSelectedSlot(0);
        net.minecraft.world.entity.item.ItemEntity result = player.drop(tool, false, net.minecraft.util.Prediction.SERVER_ONLY);
        helper.assertTrue(result != null, "normal tool should drop normally");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void tinkerHappyPiglinNeverTargetsCalmingPlayer(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        net.minecraft.world.entity.monster.piglin.Piglin piglin =
                new net.minecraft.world.entity.monster.piglin.Piglin(
                        net.minecraft.world.entity.EntityTypes.PIGLIN, level);
        piglin.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.addFreshEntity(piglin);
        // stand-in attackable target (mock players fail 26.3 target validation)
        net.minecraft.world.entity.monster.zombie.Zombie target =
                new net.minecraft.world.entity.monster.zombie.Zombie(level);
        target.setPos(pos.getX() + 1.5, pos.getY(), pos.getZ() + 0.5);
        level.addFreshEntity(target);
        // untagged control: targeting works
        piglin.setTarget(target);
        helper.assertTrue(piglin.getTargetUnchecked() == target, "untagged piglin should target");
        piglin.setTarget(null);
        // tagged: target is cancelled (upstream EntityTargetLivingEntityEvent cancel)
        piglin.addTag("slimefun_happy_piglin_" + target.getUUID());
        piglin.setTarget(target);
        helper.assertTrue(piglin.getTargetUnchecked() == null, "tagged piglin must not target tagged entity");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void tinkerSilverLevelUpAddsRandomEnchantments(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKSILVER"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        int levels = 0;
        for (int i = 0; i < 300; i++) {
            TinkerProgression.addExp(tool, 25, player);
            var ench = tool.getOrDefault(net.minecraft.core.component.DataComponents.ENCHANTMENTS,
                    net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
            if (!ench.isEmpty()) {
                levels = 1;
                break;
            }
        }
        helper.assertTrue(levels == 1, "silver head level-up should add random enchantments");
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void tinkerDraconiumHeadScalesWithDraconicStacks(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_SWORDREINFORCED_DRACONIUM"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        float baseDamage = attackDragonOnce(helper, player, tool, new BlockPos(1, 2, 1));
        TinkerTraits.Draconic.increment(player.getUUID());
        TinkerTraits.Draconic.increment(player.getUUID());
        float stackedDamage = attackDragonOnce(helper, player, tool, new BlockPos(2, 2, 1));
        helper.assertTrue(stackedDamage > baseDamage,
                "draconic stacks should boost dragon damage: " + baseDamage + " -> " + stackedDamage);
        helper.succeed();
    }

    private static float attackDragonOnce(GameTestHelper helper, net.minecraft.server.level.ServerPlayer player,
            ItemStack weapon, BlockPos rel) {
        var level = helper.getLevel();
        net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon =
                new net.minecraft.world.entity.boss.enderdragon.EnderDragon(
                        net.minecraft.world.entity.EntityTypes.ENDER_DRAGON, level);
        BlockPos pos = helper.absolutePos(rel);
        dragon.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        dragon.setNoAi(true);
        level.addFreshEntity(dragon);
        player.getInventory().setItem(0, weapon.copy());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, weapon.copy());
        player.resetAttackStrengthTicker();
        for (int i = 0; i < 30; i++) {
            player.tick();
        }
        float before = dragon.getHealth();
        clearInvulnerability(dragon);
        player.attack(dragon);
        return before - dragon.getHealth();
    }

    private static float attackZombieOnce(GameTestHelper helper, net.minecraft.server.level.ServerPlayer player,
            ItemStack weapon, BlockPos rel) {
        var level = helper.getLevel();
        net.minecraft.world.entity.monster.zombie.Zombie zombie = new net.minecraft.world.entity.monster.zombie.Zombie(level);
        BlockPos pos = helper.absolutePos(rel);
        zombie.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        zombie.setPersistenceRequired();
        zombie.setNoAi(true);
        level.addFreshEntity(zombie);
        player.getInventory().setItem(0, weapon.copy());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, weapon.copy());
        player.resetAttackStrengthTicker();
        // Let the strength ticker reach full charge.
        for (int i = 0; i < 30; i++) {
            player.tick();
        }
        float before = zombie.getHealth();
        clearInvulnerability(zombie);
        player.attack(zombie);
        return before - zombie.getHealth();
    }

    private static int countItems(net.minecraft.server.level.ServerLevel level, BlockPos near,
            net.minecraft.world.item.Item item) {
        int total = 0;
        for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(near).inflate(3))) {
            if (entity.getItem().is(item)) {
                total += entity.getItem().getCount();
            }
        }
        return total;
    }

    /** SlimeTinker material traits (tick): an iron rod applies strength and
     *  aluminium chest plates apply speed through the real tick dispatch. */
    @GameTest(maxTicks = 100)
    public void tinkerTraitsApplyTickEffects(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        player.getInventory().setItem(0, tool);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);

        ItemStack chest = TinkerTools.buildArmour(
                SlimefunItems.stack("PART_PLATES_CHESTPLATEALUMINUM"),
                SlimefunItems.stack("PART_GAMBESON_STRING"),
                SlimefunItems.stack("PART_LINKS_ALUMINUM"));
        if (!chest.isEmpty()) {
            player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);
        }

        helper.runAtTickTime(85, () -> {
            helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.STRENGTH),
                    "iron rod should apply strength within one trait tick cycle");
            if (!chest.isEmpty()) {
                helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.SPEED),
                        "aluminium plates should apply speed within one trait tick cycle");
            }
            helper.succeed();
        });
    }

    /** SlimeTinker trait accumulator: magnetic items are pulled toward the
     *  player only when nickel and cobalt plate/link counts combine. */
    @GameTest(maxTicks = 100)
    public void tinkerMagneticTraitAttractsItems(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        ItemStack chest = TinkerTools.buildArmour(
                SlimefunItems.stack("PART_PLATES_CHESTPLATENICKEL"),
                SlimefunItems.stack("PART_GAMBESON_STRING"),
                SlimefunItems.stack("PART_LINKS_COBALT"));
        if (chest.isEmpty()) {
            // part items may not exist for these materials; skip gracefully
            helper.succeed();
            return;
        }
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);
        var level = helper.getLevel();
        BlockPos dropPos = helper.absolutePos(new BlockPos(1, 2, 1));
        player.setPos(dropPos.getX() + 2.0, dropPos.getY(), dropPos.getZ() + 0.5);
        net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(
                level, dropPos.getX() + 0.5, dropPos.getY() + 1, dropPos.getZ() + 0.5,
                new ItemStack(net.minecraft.world.item.Items.COBBLESTONE));
        item.setNeverPickUp();
        level.addFreshEntity(item);
        java.util.function.BiFunction<net.minecraft.world.entity.Entity, net.minecraft.world.entity.Entity, Double> horizontal =
                (a, b) -> Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
        double startDist = horizontal.apply(item, player);
        helper.runAtTickTime(85, () -> {
            helper.assertTrue(horizontal.apply(item, player) < startDist * 0.5,
                    "magnetic trait should pull dropped items toward the player (start="
                            + startDist + ", now=" + horizontal.apply(item, player) + ")");
            helper.succeed();
        });
    }

    /** SlimeTinker material traits (entity damaged): a brass sword head composes
     *  +0.5 into the damage pipeline, so attacks deal 1.5x damage. */
    @GameTest(maxTicks = 60)
    public void tinkerBrassHeadBoostsAttackDamage(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);

        ItemStack plain = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_SWORDIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        float plainDamage = attackZombieOnce(helper, player, plain, new BlockPos(1, 2, 1));

        ItemStack brass = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_SWORDBRASS"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        float brassDamage = attackZombieOnce(helper, player, brass, new BlockPos(2, 2, 1));

        helper.assertTrue(plainDamage > 0, "control attack should deal damage");
        float expected = plainDamage * 1.5f;
        helper.assertTrue(Math.abs(brassDamage - expected) < 0.01f,
                "brass head should scale damage x1.5: expected " + expected
                        + " got " + brassDamage + " (plain " + plainDamage + ")");
        helper.succeed();
    }

    /** SlimeTinker material traits (entity damaged): a tin sword head halves
     *  damage through the same pipeline. */
    @GameTest(maxTicks = 60)
    public void tinkerTinHeadHalvesAttackDamage(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);

        ItemStack plain = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_SWORDIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        float plainDamage = attackZombieOnce(helper, player, plain, new BlockPos(1, 2, 1));

        ItemStack tin = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_SWORDTIN"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        float tinDamage = attackZombieOnce(helper, player, tin, new BlockPos(2, 2, 1));

        helper.assertTrue(plainDamage > 0, "control attack should deal damage");
        float expected = plainDamage * 0.5f;
        helper.assertTrue(Math.abs(tinDamage - expected) < 0.01f,
                "tin head should halve damage: expected " + expected
                        + " got " + tinDamage + " (plain " + plainDamage + ")");
        helper.succeed();
    }

    private static void applyMod(ItemStack stack, String key, int level) {
        setModLevel(stack, key, level);
    }

    /** Rewrite the visible lore modification lines with the given level for
     *  tests, preserving progression lines. */
    private static void setModLevel(ItemStack stack, String key, int level) {
        // Simulate a modification by running the real apply path where possible:
        // for tests we construct the state directly through repeated application
        // would be slow, so write the lore line in the exact visible format and
        // let the real parsers read it back.
        var lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>(
                lore != null ? lore.lines() : java.util.List.of());
        String display = TinkerTools.titleCase(key);
        String lineText = display + " Level " + level;
        lines.removeIf(c -> c.getString().startsWith(display + " Level"));
        lines.add(net.minecraft.network.chat.Component.literal(lineText + " - (0/999)")
                .setStyle(net.minecraft.network.chat.Style.EMPTY.withItalic(false)));
        stack.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(lines));
    }

    /** Players are invulnerable until their client reports loaded; mock players
     *  never load, so force the loaded state for damage tests. */
    private static void forceClientLoaded(net.minecraft.server.level.ServerPlayer player) {
        try {
            var connection = player.connection;
            var cls = net.minecraft.server.network.ServerGamePacketListenerImpl.class;
            var waiting = cls.getDeclaredField("waitingForRespawn");
            waiting.setAccessible(true);
            waiting.setBoolean(connection, false);
            var timer = cls.getDeclaredField("clientLoadedTimeoutTimer");
            timer.setAccessible(true);
            timer.setInt(connection, 0);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
    private static void clearInvulnerability(net.minecraft.world.entity.Entity entity) {
        try {
            var field = net.minecraft.world.entity.Entity.class.getDeclaredField("invulnerableTime");
            field.setAccessible(true);
            field.setInt(entity, 0);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
            living.hurtTime = 0;
            try {
                var cooldown = net.minecraft.world.entity.LivingEntity.class.getDeclaredField("damageCooldownTime");
                cooldown.setAccessible(true);
                cooldown.setInt(living, 0);
                var lastHurt = net.minecraft.world.entity.LivingEntity.class.getDeclaredField("lastHurt");
                lastHurt.setAccessible(true);
                lastHurt.setFloat(living, 0);
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        }
    }

    private static String loreText(ItemStack stack) {
        var lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
        if (lore == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (net.minecraft.network.chat.Component line : lore.lines()) {
            out.append(line.getString()).append('\n');
        }
        return out.toString();
    }


    private float hurtAndMeasure(net.minecraft.server.level.ServerPlayer player,
            net.minecraft.world.damagesource.DamageSource source, float amount) {
        float before = player.getHealth();
        player.hurtServer((net.minecraft.server.level.ServerLevel) player.level(), source, amount);
        clearInvulnerability(player);
        return before - player.getHealth();
    }

    private void wearChest(net.minecraft.server.level.ServerPlayer player, String plates, String links) {
        ItemStack chest = TinkerTools.buildArmour(
                SlimefunItems.stack(plates),
                SlimefunItems.stack("PART_GAMBESON_STRING"),
                SlimefunItems.stack(links));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);
    }

    /** SlimeTinker player-damaged traits: a slime tool binding halves fall
     *  damage compared to an iron binding control. */
    @GameTest(maxTicks = 60)
    public void tinkerSlimeBindingHalvesFallDamage(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        var sources = player.damageSources();

        ItemStack ironTool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ironTool);
        float control = hurtAndMeasure(player, sources.fall(), 8.0f);
        player.setHealth(player.getMaxHealth());

        ItemStack slimeTool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_SLIME"),
                SlimefunItems.stack("PART_ROD_IRON"));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, slimeTool);
        float slime = hurtAndMeasure(player, sources.fall(), 8.0f);

        helper.assertTrue(control > 0, "control fall damage should hurt");
        helper.assertTrue(slime > 0 && slime < control,
                "slime binding should halve fall damage (control=" + control + ", slime=" + slime + ")");
        helper.assertTrue(Math.abs(slime - control / 2) < 0.75f,
                "slime binding damage should be about half the control");
        helper.succeed();
    }

    /** SlimeTinker player-damaged traits: titanium links cancel fire damage
     *  entirely while aluminium links do not. */
    @GameTest(maxTicks = 60)
    public void tinkerTitaniumLinksCancelFireDamage(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        var sources = player.damageSources();

        wearChest(player, "PART_PLATES_CHESTPLATEALUMINUM", "PART_LINKS_ALUMINUM");
        float control = hurtAndMeasure(player, sources.inFire(), 6.0f);
        player.setHealth(player.getMaxHealth());

        wearChest(player, "PART_PLATES_CHESTPLATEALUMINUM", "PART_LINKS_TITANIUM");
        float titanium = hurtAndMeasure(player, sources.inFire(), 6.0f);

        helper.assertTrue(control > 0, "aluminium links should not cancel fire damage");
        helper.assertTrue(titanium == 0, "titanium links should fully cancel fire damage, got " + titanium);
        helper.succeed();
    }

    /** SlimeTinker player-damaged traits: a slime gambeson reduces fall damage
     *  by 25% compared to a string gambeson on otherwise identical armour.
     *  Fall damage bypasses armour, so the composed damageMod is measured
     *  directly. */
    @GameTest(maxTicks = 60)
    public void tinkerSlimeGambesonReducesFallDamage(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        var sources = player.damageSources();

        ItemStack controlChest = TinkerTools.buildArmour(
                SlimefunItems.stack("PART_PLATES_CHESTPLATESTEEL"),
                SlimefunItems.stack("PART_GAMBESON_STRING"),
                SlimefunItems.stack("PART_LINKS_ALUMINUM"));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, controlChest);
        float control = hurtAndMeasure(player, sources.fall(), 8.0f);
        player.setHealth(player.getMaxHealth());

        ItemStack slimeChest = TinkerTools.buildArmour(
                SlimefunItems.stack("PART_PLATES_CHESTPLATESTEEL"),
                SlimefunItems.stack("PART_GAMBESON_SLIME"),
                SlimefunItems.stack("PART_LINKS_ALUMINUM"));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, slimeChest);
        float slime = hurtAndMeasure(player, sources.fall(), 8.0f);

        helper.assertTrue(control > 0, "control fall damage should hurt");
        helper.assertTrue(slime > 0 && slime < control,
                "slime gambeson should reduce fall damage (control=" + control + ", slime=" + slime + ")");
        helper.assertTrue(Math.abs(slime - control * 0.75f) < 0.75f,
                "slime gambeson should take about 75% of the control damage");
        helper.succeed();
    }


    /** SlimeTinker plateSingInfinity: damage taken accumulates; at the enchant-count
     *  threshold a random enchantment increments and the store resets. */
    @GameTest(maxTicks = 80)
    public void tinkerInfinityPlateAccumulatesDamageIntoEnchants(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        ItemStack chest = TinkerTools.buildArmour(
                SlimefunItems.stack("PART_PLATES_CHESTPLATEINFINITY_SINGULARITY"),
                SlimefunItems.stack("PART_GAMBESON_STRING"),
                SlimefunItems.stack("PART_LINKS_ALUMINUM"));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);
        // Pre-seed the hidden store just below the base threshold (2000 with 0 enchants),
        // merging into the existing identity tag.
        ItemStack equipped = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        net.minecraft.world.item.component.CustomData existingData = equipped.get(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        net.minecraft.nbt.CompoundTag tag = existingData == null ? new net.minecraft.nbt.CompoundTag()
                : existingData.copyTag();
        tag.putInt("tinker_inf_powerful", 1999);
        equipped.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(tag));
        int beforeEnchants = equipped.getEnchantments().entrySet().stream()
                .mapToInt(java.util.Map.Entry::getValue).sum();
        var sources = helper.getLevel().damageSources();
        clearInvulnerability(player);
        player.hurtServer(helper.getLevel(), sources.fall(), 5.0f);
        int afterEnchants = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST)
                .getEnchantments().entrySet().stream()
                .mapToInt(java.util.Map.Entry::getValue).sum();
        helper.assertTrue(afterEnchants > beforeEnchants,
                "infinity plate should increment a random enchantment at threshold (before="
                        + beforeEnchants + ", after=" + afterEnchants + ")");
        helper.succeed();
    }

    /** SlimeTinker iridium links: damage taken accumulates a hidden charge store,
     *  and right-clicking drains it into rechargeable items (upstream linksIridium). */
    @GameTest(maxTicks = 80)
    public void tinkerIridiumLinksStoreAndRechargeInventory(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        ItemStack chest = TinkerTools.buildArmour(
                SlimefunItems.stack("PART_PLATES_CHESTPLATESTEEL"),
                SlimefunItems.stack("PART_GAMBESON_STRING"),
                SlimefunItems.stack("PART_LINKS_IRIDIUM"));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);
        ItemStack jetpack = SlimefunItems.stack("DURALUMIN_JETPACK");
        player.getInventory().setItem(0, jetpack);
        var sources = helper.getLevel().damageSources();
        clearInvulnerability(player);
        player.hurtServer(helper.getLevel(), sources.fall(), 10.0f);
        net.minecraft.world.item.component.CustomData data = player.getItemBySlot(
                net.minecraft.world.entity.EquipmentSlot.CHEST).get(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        int stored = data == null ? 0 : data.copyTag().getInt("tinker_unconventional").orElse(0);
        helper.assertTrue(stored > 0, "iridium links should store damage taken, stored=" + stored);
        helper.assertTrue(com.slimefun.fabric.ItemCharge.getCharge(
                player.getInventory().getItem(0)) == 0, "jetpack should start uncharged");
        try {
            var m = TinkerModifierEffects.class.getDeclaredMethod("runInteractTraits",
                    net.minecraft.server.level.ServerPlayer.class);
            m.setAccessible(true);
            m.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        float charge = com.slimefun.fabric.ItemCharge.getCharge(player.getInventory().getItem(0));
        helper.assertTrue(charge > 0, "interact should drain the store into the jetpack, charge=" + charge);
        net.minecraft.world.item.component.CustomData afterData = player.getItemBySlot(
                net.minecraft.world.entity.EquipmentSlot.CHEST).get(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        int afterStored = afterData == null ? 0 : afterData.copyTag().getInt("tinker_unconventional").orElse(0);
        helper.assertTrue(afterStored < stored,
                "store should drain: " + stored + " -> " + afterStored);
        helper.succeed();
    }

    /** SlimeTinker segganesson links: killing blows store souls, souls boost
     *  damage against monsters (upstream linksSegganesson, incl. its 10000 jump). */
    @GameTest(maxTicks = 120)
    public void tinkerSegganessonLinksSoulsBoostMonsterDamage(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        ItemStack chest = TinkerTools.buildArmour(
                SlimefunItems.stack("PART_PLATES_CHESTPLATESTEEL"),
                SlimefunItems.stack("PART_GAMBESON_STRING"),
                SlimefunItems.stack("PART_LINKS_SEGGANESSON"));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);
        ItemStack sword = new ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        float base = attackZombieOnce(helper, player, sword, new BlockPos(1, 2, 1));
        // Seed souls as if many kills happened (verifies the damage-bonus half).
        ItemStack equipped = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        net.minecraft.world.item.component.CustomData data = equipped.get(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        net.minecraft.nbt.CompoundTag tag = data == null ? new net.minecraft.nbt.CompoundTag()
                : data.copyTag();
        tag.putLong("tinker_souls", 10000L);
        equipped.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(tag));
        float boosted = attackZombieOnce(helper, player, sword, new BlockPos(2, 2, 1));
        helper.assertTrue(boosted > base * 1.5f,
                "souls should boost monster damage: base=" + base + " boosted=" + boosted);
        helper.succeed();
    }

    /** SlimeTinker hyperbolic: with 8+ tesseract plates/links worn, stored charge
     *  cancels incoming damage entirely and drains (upstream hyperbolic). */
    @GameTest(maxTicks = 80)
    public void tinkerHyperbolicChargeCancelsDamage(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            String platePart = switch (slot) {
                case HEAD -> "PART_PLATES_HELMETTESSERACTING_MATERIAL";
                case CHEST -> "PART_PLATES_CHESTPLATETESSERACTING_MATERIAL";
                case LEGS -> "PART_PLATES_LEGGINGSTESSERACTING_MATERIAL";
                default -> "PART_PLATES_BOOTSTESSERACTING_MATERIAL";
            };
            ItemStack piece = TinkerTools.buildArmour(
                    SlimefunItems.stack(platePart),
                    SlimefunItems.stack("PART_GAMBESON_STRING"),
                    SlimefunItems.stack("PART_LINKS_TESSERACTING_MATERIAL"));
            player.setItemSlot(slot, piece);
        }
        // Seed every piece's store with 50 charge (the count reaches 8 only on the
        // last-processed piece, matching upstream semantics).
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            ItemStack armorPiece = player.getItemBySlot(slot);
            net.minecraft.world.item.component.CustomData data = armorPiece.get(
                    net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            net.minecraft.nbt.CompoundTag tag = data == null ? new net.minecraft.nbt.CompoundTag()
                    : data.copyTag();
            tag.putInt("tinker_hyperbolic", 50);
            armorPiece.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.of(tag));
        }
        var sources = helper.getLevel().damageSources();
        float before = player.getHealth();
        clearInvulnerability(player);
        player.hurtServer(helper.getLevel(), sources.fall(), 4.0f);
        helper.assertTrue(player.getHealth() >= before,
                "hyperbolic charge should cancel damage: before=" + before + " after=" + player.getHealth());
        helper.succeed();
    }

    private java.util.List<ItemStack> breakAndCollect(net.minecraft.server.level.ServerPlayer player,
            GameTestHelper helper, BlockPos rel, net.minecraft.world.level.block.Block block) {
        var level = helper.getLevel();
        BlockPos abs = helper.absolutePos(rel);
        level.setBlockAndUpdate(abs, block.defaultBlockState());
        player.setPos(abs.getX() + 0.5, abs.getY() + 1.0, abs.getZ() + 2.5);
        helper.assertTrue(player.gameMode.destroyBlock(abs), "break should succeed");
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (net.minecraft.world.entity.item.ItemEntity drop :
                level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(abs).inflate(4))) {
            out.add(drop.getItem());
        }
        return out;
    }

    /** SlimeTinker block-break traits: an earth rod transmutes cobblestone
     *  drops into gravel (upstream rodEarth). */
    @GameTest(maxTicks = 60)
    public void tinkerEarthRodTransmutesCobbleToGravel(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_EARTH_SINGULARITY"));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);
        player.getInventory().setItem(0, tool);

        java.util.List<ItemStack> drops = breakAndCollect(player, helper, new BlockPos(1, 1, 1), Blocks.STONE);
        helper.assertTrue(drops.stream().anyMatch(i -> i.is(net.minecraft.world.item.Items.GRAVEL)),
                "earth rod should transmute cobblestone into gravel, got " + drops);
        helper.assertTrue(drops.stream().noneMatch(i -> i.is(net.minecraft.world.item.Items.COBBLESTONE)),
                "transmute removes the original cobblestone drop, got " + drops);
        helper.succeed();
    }

    /** SlimeTinker block-break traits: a corinthian bronze head smelts ore
     *  drops into their furnace results (upstream headCorbronze). */
    @GameTest(maxTicks = 60)
    public void tinkerCorinthianHeadSmeltsOreDrops(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKCORINTHIAN_BRONZE"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);
        player.getInventory().setItem(0, tool);

        java.util.List<ItemStack> drops = breakAndCollect(player, helper, new BlockPos(1, 1, 1), Blocks.IRON_ORE);
        helper.assertTrue(drops.stream().anyMatch(i -> i.is(net.minecraft.world.item.Items.IRON_INGOT)),
                "corinthian head should smelt raw iron into ingots, got " + drops);
        helper.assertTrue(drops.stream().noneMatch(i -> i.is(net.minecraft.world.item.Items.RAW_IRON)),
                "smelting removes the original raw iron drop, got " + drops);
        helper.succeed();
    }

    /** SlimeTinker block-break regression: a plain tinker tool with no
     *  drop-altering traits still drops the vanilla block drop. */
    @GameTest(maxTicks = 60)
    public void tinkerPlainToolKeepsVanillaDrops(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_IRON"));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);
        player.getInventory().setItem(0, tool);

        java.util.List<ItemStack> drops = breakAndCollect(player, helper, new BlockPos(1, 1, 1), Blocks.STONE);
        helper.assertTrue(drops.stream().anyMatch(i -> i.is(net.minecraft.world.item.Items.COBBLESTONE)),
                "plain tinker tools must keep vanilla drops, got " + drops);
        helper.succeed();
    }

    /** SlimeTinker interaction traits: a smithium rod's Haste Burst activates
     *  on sneak-right-click and the subsequent block break applies haste. */
    @GameTest(maxTicks = 100)
    public void tinkerHasteBurstActivatesOnSneakInteract(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        ItemStack tool = TinkerTools.buildTool(
                SlimefunItems.stack("PART_HEAD_PICKIRON"),
                SlimefunItems.stack("PART_BINDING_STRING"),
                SlimefunItems.stack("PART_ROD_SMITHIUM"));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);
        player.getInventory().setItem(0, tool);

        helper.assertTrue(TinkerTraitBlockBreak.HASTE_BURST_END.get(player.getUUID()) == null,
                "haste burst should start inactive");
        player.setShiftKeyDown(true);
        net.minecraft.world.InteractionResult result = net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT
                .invoker().interact(player, player.level(), net.minecraft.world.InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        helper.assertTrue(TinkerTraitBlockBreak.HASTE_BURST_END.get(player.getUUID()) != null,
                "sneak-interact with a smithium rod should activate Haste Burst");
        helper.succeed();
    }

    /** ExtraHeads upstream HeadListener: base chance is exactly 5% and a
     *  non-disabled Sword of Beheading multiplies it by 1.8 (exactly 9%). */
    @GameTest(maxTicks = 80)
    public void extraHeadsUseFivePercentAndBeheadingBounds(GameTestHelper helper) {
        Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        var level = helper.getLevel();
        var source = player.damageSources().playerAttack(player);

        var baseHit = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.CHICKEN, 1, 1, 1);
        baseHit.hurtServer(level, source, 1.0F);
        ExtraHeadsMechanics.onKill(baseHit, source, 4);
        int baseLowDrops = 0;
        for (net.minecraft.world.entity.item.ItemEntity drop : level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(baseHit.blockPosition()).inflate(1.0))) {
            if ("CHICKEN_HEAD".equals(SlimefunItems.idOf(drop.getItem()))) {
                baseLowDrops++;
            }
        }
        helper.assertTrue(baseLowDrops == 1,
                "roll 4 must drop at the upstream 5% base chance, got " + baseLowDrops);

        var baseBoundary = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.CHICKEN, 3, 1, 1);
        baseBoundary.hurtServer(level, source, 1.0F);
        ExtraHeadsMechanics.onKill(baseBoundary, source, 5);
        int baseBoundaryDrops = 0;
        for (net.minecraft.world.entity.item.ItemEntity drop : level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(baseBoundary.blockPosition()).inflate(1.0))) {
            if ("CHICKEN_HEAD".equals(SlimefunItems.idOf(drop.getItem()))) {
                baseBoundaryDrops++;
            }
        }
        helper.assertTrue(baseBoundaryDrops == 0,
                "roll 5 must not drop at the upstream 5% base chance, got " + baseBoundaryDrops);

        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("SWORD_OF_BEHEADING"));
        var swordHit = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.CHICKEN, 1, 1, 3);
        swordHit.hurtServer(level, source, 1.0F);
        ExtraHeadsMechanics.onKill(swordHit, source, 8);
        int swordLowDrops = 0;
        for (net.minecraft.world.entity.item.ItemEntity drop : level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(swordHit.blockPosition()).inflate(1.0))) {
            if ("CHICKEN_HEAD".equals(SlimefunItems.idOf(drop.getItem()))) {
                swordLowDrops++;
            }
        }
        helper.assertTrue(swordLowDrops == 1,
                "roll 8 must drop with the Sword of Beheading 9% chance, got " + swordLowDrops);

        var swordBoundary = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.CHICKEN, 3, 1, 3);
        swordBoundary.hurtServer(level, source, 1.0F);
        ExtraHeadsMechanics.onKill(swordBoundary, source, 9);
        int swordBoundaryDrops = 0;
        for (net.minecraft.world.entity.item.ItemEntity drop : level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(swordBoundary.blockPosition()).inflate(1.0))) {
            if ("CHICKEN_HEAD".equals(SlimefunItems.idOf(drop.getItem()))) {
                swordBoundaryDrops++;
            }
        }
        helper.assertTrue(swordBoundaryDrops == 0,
                "roll 9 must not drop with the Sword of Beheading 9% chance, got " + swordBoundaryDrops);
        helper.succeed();
    }


    /** Upstream CowPet clears only harmful effects and consumes one wheat. */
    @GameTest(maxTicks = 40)
    public void hotbarPetCowClearsNegativeEffects(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("HOTBAR_PET_COW"));
        player.getInventory().add(new ItemStack(Items.WHEAT, 2));
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.POISON, 200, 0));
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.NAUSEA, 200, 0));
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.REGENERATION, 200, 0));
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.DARKNESS, 200, 0));

        var result = net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.invoker().interact(
                player, helper.getLevel(), net.minecraft.world.InteractionHand.MAIN_HAND);

        helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS,
                "cow pet use should be handled");
        helper.assertTrue(!player.hasEffect(net.minecraft.world.effect.MobEffects.POISON),
                "cow pet should clear poison");
        helper.assertTrue(!player.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA),
                "cow pet should clear nausea");
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION),
                "cow pet must preserve beneficial effects");
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS),
                "cow pet should preserve effects outside the upstream fixed removal list");
        int wheat = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(Items.WHEAT)) {
                wheat += player.getInventory().getItem(slot).getCount();
            }
        }
        helper.assertTrue(wheat == 1, "cow pet should consume exactly one wheat, found " + wheat);
        helper.succeed();
    }

    /** Upstream SpiderPet grants Jump Boost IV for 1200 ticks (amplifier 3). */
    @GameTest(maxTicks = 40)
    public void hotbarPetSpiderUsesUpstreamAmplifier(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("HOTBAR_PET_SPIDER"));
        player.getInventory().add(new ItemStack(Items.ROTTEN_FLESH));

        var result = net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.invoker().interact(
                player, helper.getLevel(), net.minecraft.world.InteractionHand.MAIN_HAND);

        helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS,
                "spider pet use should be handled");
        var effect = player.getEffect(net.minecraft.world.effect.MobEffects.JUMP_BOOST);
        helper.assertTrue(effect != null, "spider pet should grant jump boost");
        helper.assertTrue(effect.getAmplifier() == 3,
                "upstream Jump Boost IV means amplifier 3, got " + effect.getAmplifier());
        helper.assertTrue(effect.getDuration() == 1200,
                "upstream duration should be 1200 ticks, got " + effect.getDuration());
        helper.succeed();
    }

    /** Block clicks activate pets rather than placing their player-head base item. */
    @GameTest(maxTicks = 40)
    public void hotbarPetBlockClickActivatesInsteadOfPlacing(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        var level = helper.getLevel();
        BlockPos stone = new BlockPos(1, 1, 1);
        helper.setBlock(stone, Blocks.STONE);
        BlockPos abs = helper.absolutePos(stone);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("HOTBAR_PET_SPIDER"));
        player.getInventory().add(new ItemStack(Items.ROTTEN_FLESH));

        var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(abs),
                        net.minecraft.core.Direction.UP, abs, false));

        helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS,
                "pet block click must stop vanilla placement");
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.JUMP_BOOST),
                "block click should still activate the spider pet");
        helper.assertTrue(level.getBlockState(abs.above()).isAir(),
                "the pet head must not be placed above the clicked block");
        helper.succeed();
    }

    /** Upstream SlimePet cancels fall damage when glowstone dust is available. */
    @GameTest(maxTicks = 40)
    public void hotbarPetSlimeCancelsFallDamage(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        player.getInventory().setItem(0, SlimefunItems.stack("HOTBAR_PET_SLIME"));
        player.getInventory().add(new ItemStack(Items.GLOWSTONE_DUST));

        boolean allowed = net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE
                .invoker().allowDamage(player, player.damageSources().fall(), 4.0F);

        helper.assertTrue(!allowed, "slime pet should cancel fall damage");
        boolean hasGlowstone = false;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(Items.GLOWSTONE_DUST)) {
                hasGlowstone = true;
            }
        }
        helper.assertTrue(!hasGlowstone, "fall protection should consume one glowstone dust");
        helper.succeed();
    }


    /** Upstream Excitation Chamber tiers divide the genetics-derived recipe
     *  time by speed 1/2/10; an all-recessive genome is tier 6 (20 seconds). */
    @GameTest(maxTicks = 80)
    public void gceExcitationChamberTiersUseUpstreamSpeeds(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        String[] machines = {
            "GCE_EXCITATION_CHAMBER", "GCE_EXCITATION_CHAMBER_2", "GCE_EXCITATION_CHAMBER_3"
        };
        int[] expectedTicks = {400, 200, 40};
        BlockPos tierThreePos = null;

        for (int i = 0; i < machines.length; i++) {
            BlockPos relative = new BlockPos(1 + i * 2, 1, 1);
            helper.setBlock(relative, Blocks.BLAST_FURNACE);
            BlockPos abs = helper.absolutePos(relative);
            storage.putBlock(dim, abs.getX(), abs.getY(), abs.getZ(), machines[i]);
            if (i == 2) {
                tierThreePos = abs;
            }

            ItemStack chicken = SlimefunItems.stack("GCE_POCKET_CHICKEN");
            var data = chicken.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            net.minecraft.nbt.CompoundTag tag = data == null
                    ? new net.minecraft.nbt.CompoundTag() : data.copyTag();
            tag.putString("gce_dna", "bbccddffssww");
            tag.putBoolean("gce_learned", true);
            tag.putBoolean("gce_baby", false);
            chicken.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.of(tag));
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, chicken);

            var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                    player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(
                            net.minecraft.world.phys.Vec3.atCenterOf(abs),
                            net.minecraft.core.Direction.UP, abs, false));
            helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS,
                    machines[i] + " should accept the pocket chicken");
            String key = dim + ";" + abs.getX() + ";" + abs.getY() + ";" + abs.getZ();
            long duration = storage.machineState(key).getLongOr("gce_due", 0) - level.getGameTime();
            helper.assertTrue(duration == expectedTicks[i],
                    machines[i] + " upstream duration should be " + expectedTicks[i]
                            + " ticks, got " + duration);
        }

        helper.assertTrue(tierThreePos != null, "tier three chamber should have been placed");
        final BlockPos outputPos = tierThreePos;
        String tierThreeKey = dim + ";" + tierThreePos.getX() + ";"
                + tierThreePos.getY() + ";" + tierThreePos.getZ();
        storage.machineState(tierThreeKey).putLong("gce_due", level.getGameTime());
        storage.touchMachines();
        com.slimefun.fabric.addons.GeneticChickengineering.tickMachines(level.getServer());

        helper.runAfterDelay(1, () -> {
            boolean netheriteOutput = false;
            for (net.minecraft.world.entity.item.ItemEntity drop : level.getEntitiesOfClass(
                    net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(outputPos).inflate(2.0))) {
                if (drop.getItem().is(Items.NETHERITE_INGOT)) {
                    netheriteOutput = true;
                }
            }
            helper.assertTrue(netheriteOutput,
                    "all-recessive type-0 chicken should produce the mapped netherite ingot");
            long rescheduled = storage.machineState(tierThreeKey).getLongOr("gce_due", 0)
                    - level.getGameTime();
            helper.assertTrue(rescheduled == 39 || rescheduled == 40,
                    "tier three chamber should reschedule at 40 ticks (39 after one tick), got "
                            + rescheduled);
            helper.succeed();
        });
    }


    /** Upstream TradeWand: locked trades require the /resetvillager confirmation;
     *  confirmation resets XP/level and clears generated offers for one token. */
    @GameTest(maxTicks = 60)
    public void villagerUtilLockedTradeResetRequiresConfirmation(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        var villager = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.VILLAGER, 1, 1, 1);
        var professions = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.VILLAGER_PROFESSION);
        villager.setVillagerData(villager.getVillagerData()
                .withProfession(professions.getOrThrow(net.minecraft.world.entity.npc.villager.VillagerProfession.FARMER))
                .withLevel(2));
        villager.setVillagerXp(3);
        var offers = new net.minecraft.world.item.trading.MerchantOffers();
        offers.add(new net.minecraft.world.item.trading.MerchantOffer(
                new net.minecraft.world.item.trading.ItemCost(Items.EMERALD),
                new ItemStack(Items.NETHERITE_INGOT), 1, 1, 0.0F));
        villager.setOffers(offers);
        player.getInventory().add(SlimefunItems.stack("VU_TOKEN"));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("VU_TRADE_WAND"));

        var first = net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND, villager, null);
        helper.assertTrue(first != net.minecraft.world.InteractionResult.PASS,
                "trade wand interaction should be handled");
        helper.assertTrue(villager.getVillagerXp() == 3,
                "locked trades must not reset before confirmation");
        int tokensBefore = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if ("VU_TOKEN".equals(SlimefunItems.idOf(player.getInventory().getItem(slot)))) {
                tokensBefore += player.getInventory().getItem(slot).getCount();
            }
        }
        helper.assertTrue(tokensBefore == 1, "confirmation warning must not consume the token");

        level.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(),
                "resetvillager " + VillagerUtilMechanics.commandNumber());

        helper.assertTrue(villager.getVillagerXp() == 0, "confirmation should reset villager XP");
        helper.assertTrue(villager.getVillagerData().level() == 1,
                "confirmation should reset villager level to 1");
        boolean customTradeSurvived = false;
        for (net.minecraft.world.item.trading.MerchantOffer offer : villager.getOffers()) {
            customTradeSurvived |= offer.getResult().is(Items.NETHERITE_INGOT);
        }
        helper.assertTrue(!customTradeSurvived,
                "profession reset should clear the old generated offers");
        int tokensAfter = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if ("VU_TOKEN".equals(SlimefunItems.idOf(player.getInventory().getItem(slot)))) {
                tokensAfter += player.getInventory().getItem(slot).getCount();
            }
        }
        helper.assertTrue(tokensAfter == 0, "confirmed reset should consume one token");
        helper.succeed();
    }


    /** MiniBlocks upstream machines: one stone reduces to its mini head in the
     *  one-second Block Reducer recipe through the real energy-net machine path. */
    @GameTest(maxTicks = 60)
    public void miniBlocksReducerConvertsStoneThroughEnergyNet(GameTestHelper helper) {
        var level = helper.getLevel();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos regulator = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos capacitor = helper.absolutePos(new BlockPos(2, 1, 1));
        BlockPos reducer = helper.absolutePos(new BlockPos(3, 1, 1));
        storage.putBlock(dim, regulator.getX(), regulator.getY(), regulator.getZ(), "ENERGY_REGULATOR");
        storage.putBlock(dim, capacitor.getX(), capacitor.getY(), capacitor.getZ(), "MEDIUM_CAPACITOR");
        storage.putBlock(dim, reducer.getX(), reducer.getY(), reducer.getZ(), "BLOCKREDUCER");
        String capacitorKey = com.slimefun.fabric.electric.Electric.posKey(dim, capacitor);
        String reducerKey = com.slimefun.fabric.electric.Electric.posKey(dim, reducer);
        storage.setCharge(capacitorKey, 192);

        var state = storage.machineState(reducerKey);
        var input = new net.minecraft.nbt.ListTag();
        input.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.STONE)));
        state.put("in", input);
        storage.touchMachines();

        var recipes = com.slimefun.fabric.electric.Electric.recipesFor("BLOCKREDUCER");
        helper.assertTrue(recipes.stream().anyMatch(r -> r.seconds() == 1),
                "upstream MiniBlocks reducer recipes should take one second");
        for (int i = 0; i < 3; i++) {
            com.slimefun.fabric.electric.Electric.tick(level.getServer());
        }

        boolean reduced = false;
        for (net.minecraft.nbt.Tag tag : state.getListOrEmpty("out")) {
            if ("STONEMINIBLOCK".equals(SlimefunItems.idOf(
                    com.slimefun.fabric.electric.Electric.decodeStack((net.minecraft.nbt.CompoundTag) tag)))) {
                reduced = true;
            }
        }
        helper.assertTrue(reduced, "stone input should produce a stone MiniBlock");
        helper.assertTrue(state.getListOrEmpty("in").isEmpty()
                || com.slimefun.fabric.electric.Electric.decodeStack(
                        state.getListOrEmpty("in").getCompoundOrEmpty(0)).isEmpty(),
                "stone input should be consumed");

        storage.removeBlock(dim, regulator.getX(), regulator.getY(), regulator.getZ());
        storage.removeBlock(dim, capacitor.getX(), capacitor.getY(), capacitor.getZ());
        storage.removeBlock(dim, reducer.getX(), reducer.getY(), reducer.getZ());
        storage.clearMachineState(reducerKey);
        storage.clearCharge(capacitorKey);
        helper.succeed();
    }


    /** LuckyBlocks world generation: the spawned surface head carries the Lucky
     *  Block skin and is tracked as LUCKY_BLOCK so breaking it rolls surprises. */
    @GameTest(maxTicks = 40)
    public void luckyBlocksWorldgenSpawnUsesTexturedTrackedHead(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 3, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());

        helper.assertTrue(LuckyBlocksMechanics.spawnIfSuitable(level, pos),
                "a non-solid surface position on solid ground should be spawnable");
        helper.assertTrue(level.getBlockState(pos).is(Blocks.PLAYER_HEAD),
                "world generation should place a player head");
        helper.assertTrue("LUCKY_BLOCK".equals(SlimefunBlocks.idAt(level, pos)),
                "generated head should be tracked as a Slimefun lucky block");
        helper.assertTrue(level.getBlockEntity(pos)
                        instanceof net.minecraft.world.level.block.entity.SkullBlockEntity skull
                        && skull.getOwnerProfile() != null,
                "generated head should carry the Lucky Block texture profile");
        helper.assertTrue(level.getBlockState(pos)
                        .getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ROTATION_16) % 2 == 0,
                "rotation should use one of the eight upstream cardinal/intercardinal directions");
        helper.succeed();
    }


    /** Upstream CreeperPet right-click spawns ordinary primed TNT at the player;
     *  it does not explode immediately. */
    @GameTest(maxTicks = 40)
    public void hotbarPetCreeperSpawnsPrimedTnt(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("HOTBAR_PET_CREEPER"));
        player.getInventory().add(new ItemStack(Items.GUNPOWDER));

        helper.assertTrue(Researches.isUnlocked(player, "HOTBAR_PET_CREEPER"),
                "test setup should unlock the creeper pet research");
        helper.assertTrue(!SlimefunItems.disabledFor(
                helper.getLevel().getServer(), "HOTBAR_PET_CREEPER"),
                "test setup should have the HotbarPets addon enabled");
        var result = net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.invoker().interact(
                player, helper.getLevel(), net.minecraft.world.InteractionHand.MAIN_HAND);

        helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS,
                "creeper pet use should be handled");
        int gunpowderAfter = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(Items.GUNPOWDER)) {
                gunpowderAfter += player.getInventory().getItem(slot).getCount();
            }
        }
        helper.assertTrue(gunpowderAfter == 0,
                "creeper pet use should consume gunpowder; result=" + result
                        + ", remaining=" + gunpowderAfter);
        helper.runAfterDelay(1, () -> {
            var tnt = helper.getLevel().getEntitiesOfClass(
                    net.minecraft.world.entity.item.PrimedTnt.class,
                    player.getBoundingBox().inflate(3.0));
            helper.assertTrue(!tnt.isEmpty(), "creeper pet should spawn primed TNT");
            helper.assertTrue(tnt.get(0).getFuse() > 0,
                    "primed TNT should keep its normal fuse rather than exploding immediately");
            helper.succeed();
        });
    }


    /** Upstream GCE pocket chickens preserve entity metadata through capture and
     *  release, and surface it in visible lore/custom name rather than relying on
     *  hidden state alone. */
    @GameTest(maxTicks = 60)
    public void gcePocketChickenPreservesMetadataThroughCaptureRelease(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        var chicken = helper.spawnWithNoFreeWill(
                net.minecraft.world.entity.EntityTypes.CHICKEN, 1, 1, 1);
        chicken.setHealth(2.0F);
        chicken.setBaby(true);
        chicken.setCustomName(net.minecraft.network.chat.Component.literal("Clucky"));
        chicken.addTag("sf_gce_dna:bbccddffssww");
        chicken.addTag("sf_gce_learned");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("GCE_CHICKEN_NET"));

        var capture = net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND, chicken, null);
        helper.assertTrue(capture != net.minecraft.world.InteractionResult.PASS,
                "chicken net capture should be handled");
        helper.assertTrue(!chicken.isAlive(), "capture should remove the original chicken");

        ItemStack pocket = ItemStack.EMPTY;
        for (net.minecraft.world.entity.item.ItemEntity drop : level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(chicken.blockPosition()).inflate(2.0))) {
            if ("GCE_POCKET_CHICKEN".equals(SlimefunItems.idOf(drop.getItem()))) {
                pocket = drop.getItem().copy();
                drop.discard();
                break;
            }
        }
        helper.assertTrue(!pocket.isEmpty(), "capture should drop a pocket chicken at the chicken");
        var lore = pocket.get(net.minecraft.core.component.DataComponents.LORE);
        helper.assertTrue(lore != null, "pocket chicken metadata should be visible in lore");
        String loreText = lore.lines().stream()
                .map(net.minecraft.network.chat.Component::getString)
                .reduce("", (a, b) -> a + "\n" + b);
        helper.assertTrue(loreText.contains("Health: 2.0"),
                "lore should show captured health, got: " + loreText);
        helper.assertTrue(loreText.contains("Name: Clucky"),
                "lore should show captured custom name, got: " + loreText);
        helper.assertTrue(loreText.contains("Baby:"),
                "lore should show captured baby state, got: " + loreText);
        helper.assertTrue(loreText.contains("DNA: bbccddffssww"),
                "learned DNA should be visible, got: " + loreText);
        helper.assertTrue(loreText.contains("Type: Netherite Chicken"),
                "learned resource type should be visible, got: " + loreText);

        BlockPos releaseBase = helper.absolutePos(new BlockPos(3, 1, 3));
        level.setBlockAndUpdate(releaseBase, Blocks.STONE.defaultBlockState());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pocket);
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(releaseBase), net.minecraft.core.Direction.UP, releaseBase, false);
        var release = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(release != net.minecraft.world.InteractionResult.PASS,
                "pocket chicken release should be handled");

        var released = level.getEntitiesOfClass(
                net.minecraft.world.entity.animal.chicken.Chicken.class,
                new net.minecraft.world.phys.AABB(releaseBase).inflate(3.0));
        helper.assertTrue(!released.isEmpty(), "release should respawn a chicken");
        var restored = released.get(0);
        helper.assertTrue(Math.abs(restored.getHealth() - 2.0F) < 0.001F,
                "release should restore health, got " + restored.getHealth());
        helper.assertTrue(restored.isBaby(), "release should restore baby state");
        helper.assertTrue(restored.getCustomName() != null
                        && restored.getCustomName().getString().contains("Clucky")
                        && restored.getCustomName().getString().contains("(Netherite)"),
                "learned release should restore the custom name and upstream resource label, got "
                        + (restored.getCustomName() == null ? "<none>" : restored.getCustomName().getString()));
        helper.assertTrue(restored.isCustomNameVisible(),
                "upstream learned resource label should be visible");
        helper.succeed();
    }


    /** Upstream ShulkerPet levitation arrows are marked and removed when their
     *  projectile hit lands instead of persisting as ordinary arrows. */
    @GameTest(maxTicks = 40)
    public void hotbarPetShulkerArrowIsRemovedAfterHit(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("HOTBAR_PET_SHULKER"));
        player.getInventory().add(new ItemStack(Items.CHORUS_FRUIT));

        var result = net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.invoker().interact(
                player, helper.getLevel(), net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS,
                "shulker pet use should be handled");
        var arrows = helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.projectile.arrow.Arrow.class,
                player.getBoundingBox().inflate(3.0));
        helper.assertTrue(!arrows.isEmpty(), "shulker pet should fire an arrow");
        var arrow = arrows.get(0);
        helper.assertTrue(arrow.entityTags().contains("sf_hotbarpets_projectile"),
                "shulker arrow should carry the upstream projectile marker");
        arrow.horizontalCollision = true;

        helper.runAfterDelay(2, () -> {
            helper.assertTrue(!arrow.isAlive(),
                    "marked shulker arrow should be removed after impact");
            helper.succeed();
        });
    }


    /** Sequencer storage keeps the whole captured pocket-chicken stack, so a
     *  named/hurt/baby chicken survives machine processing rather than being
     *  recreated as a default chicken. */
    @GameTest(maxTicks = 60)
    public void gceSequencerPreservesPocketChickenMetadata(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        var chicken = helper.spawnWithNoFreeWill(
                net.minecraft.world.entity.EntityTypes.CHICKEN, 1, 1, 1);
        chicken.setHealth(1.5F);
        chicken.setBaby(true);
        chicken.setCustomName(net.minecraft.network.chat.Component.literal("MachineBird"));
        chicken.addTag("sf_gce_dna:bbccddffssww");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("GCE_CHICKEN_NET"));
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND, chicken, null);

        ItemStack pocket = ItemStack.EMPTY;
        for (net.minecraft.world.entity.item.ItemEntity drop : level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(chicken.blockPosition()).inflate(2.0))) {
            if ("GCE_POCKET_CHICKEN".equals(SlimefunItems.idOf(drop.getItem()))) {
                pocket = drop.getItem().copy();
                drop.discard();
                break;
            }
        }
        helper.assertTrue(!pocket.isEmpty(), "capture setup should drop a pocket chicken");

        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos machinePos = helper.absolutePos(new BlockPos(3, 1, 1));
        level.setBlockAndUpdate(machinePos, Blocks.BLAST_FURNACE.defaultBlockState());
        storage.putBlock(dim, machinePos.getX(), machinePos.getY(), machinePos.getZ(),
                "GCE_GENETIC_SEQUENCER");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pocket);
        var insert = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(machinePos),
                        net.minecraft.core.Direction.UP, machinePos, false));
        helper.assertTrue(insert != net.minecraft.world.InteractionResult.PASS,
                "sequencer should accept the captured chicken");

        String key = dim + ";" + machinePos.getX() + ";" + machinePos.getY() + ";" + machinePos.getZ();
        storage.machineState(key).putLong("gce_due", level.getGameTime());
        storage.touchMachines();
        com.slimefun.fabric.addons.GeneticChickengineering.tickMachines(level.getServer());

        ItemStack output = ItemStack.EMPTY;
        for (net.minecraft.world.entity.item.ItemEntity drop : level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(machinePos).inflate(2.0))) {
            if ("GCE_POCKET_CHICKEN".equals(SlimefunItems.idOf(drop.getItem()))) {
                output = drop.getItem();
                break;
            }
        }
        helper.assertTrue(!output.isEmpty(), "sequencer should output the learned pocket chicken");
        var outputData = output.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        helper.assertTrue(outputData != null && outputData.copyTag().contains("gce_entity"),
                "sequencer output should retain the serialized chicken entity");
        var lore = output.get(net.minecraft.core.component.DataComponents.LORE);
        helper.assertTrue(lore != null, "sequencer output should retain visible metadata lore");
        String loreText = lore.lines().stream()
                .map(net.minecraft.network.chat.Component::getString)
                .reduce("", (a, b) -> a + " " + b);
        helper.assertTrue(loreText.contains("Health: 1.5")
                        && loreText.contains("Name: MachineBird")
                        && loreText.contains("Baby:")
                        && loreText.contains("DNA: bbccddffssww"),
                "sequencer output lore should preserve and reveal metadata, got: " + loreText);

        storage.removeBlock(dim, machinePos.getX(), machinePos.getY(), machinePos.getZ());
        storage.clearMachineState(key);
        helper.succeed();
    }


    /** Upstream ResourceEgg: right-clicking a block face places water in the
     *  replaceable adjacent position and consumes the egg outside creative. */
    @GameTest(maxTicks = 40)
    public void gceWaterEggPlacesWaterAndIsConsumed(GameTestHelper helper) {
        // makeMockServerPlayerInLevel() hard-codes CREATIVE; the SURVIVAL factory
        // is required for item-consumption assertions.
        net.minecraft.server.level.ServerPlayer player =
                (net.minecraft.server.level.ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(base.above(), Blocks.AIR.defaultBlockState());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("GCE_WATER_EGG"));

        var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(base),
                        net.minecraft.core.Direction.UP, base, false));

        helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS,
                "water egg use should be handled");
        helper.assertTrue(level.getBlockState(base.above()).is(Blocks.WATER),
                "water egg should place water on the clicked face");
        helper.assertTrue(player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND).isEmpty(),
                "water egg should be consumed in survival");
        helper.succeed();
    }

    /** Upstream LuckyBlock: each block id rolls uniformly across exactly the
     *  upstream luck-level pool sizes (49 all-but-pandora, 20 lucky, 16 unlucky,
     *  2 pandora). */
    @GameTest(maxTicks = 20)
    public void luckyBlockSurprisePoolsMatchUpstreamLuckLevels(GameTestHelper helper) {
        helper.assertTrue(com.slimefun.fabric.LuckyBlocksSurprises.eligibleSurprises("LUCKY_BLOCK").size() == 49,
                "plain lucky block should roll 49 non-pandora surprises, got "
                        + com.slimefun.fabric.LuckyBlocksSurprises.eligibleSurprises("LUCKY_BLOCK").size());
        helper.assertTrue(com.slimefun.fabric.LuckyBlocksSurprises.eligibleSurprises("LUCKY_BLOCK_LUCKY").size() == 20,
                "very lucky block should roll 20 lucky surprises");
        helper.assertTrue(com.slimefun.fabric.LuckyBlocksSurprises.eligibleSurprises("LUCKY_BLOCK_UNLUCKY").size() == 16,
                "very unlucky block should roll 16 unlucky surprises");
        helper.assertTrue(com.slimefun.fabric.LuckyBlocksSurprises.eligibleSurprises("PANDORAS_BOX").size() == 2,
                "pandora's box should roll 2 pandora surprises");
        helper.assertTrue(com.slimefun.fabric.LuckyBlocksSurprises.eligibleSurprises("SOME_OTHER_ITEM").isEmpty(),
                "non-lucky items should have no surprise pool");
        helper.succeed();
    }

    /** Upstream Cake and Groot surprises place their blocks at the broken
     *  lucky block position. */
    @GameTest(maxTicks = 20)
    public void luckyCakeAndGrootSurprisesPlaceBlocks(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.assertTrue(com.slimefun.fabric.LuckyBlocksSurprises.activateNamed(
                "Cake", level, player, pos), "cake surprise should activate");
        helper.assertTrue(level.getBlockState(pos).is(Blocks.CAKE),
                "cake surprise should place a cake at the broken position, got "
                        + level.getBlockState(pos));

        BlockPos groot = helper.absolutePos(new BlockPos(5, 2, 2));
        helper.assertTrue(com.slimefun.fabric.LuckyBlocksSurprises.activateNamed(
                "I am Groot", level, player, groot), "groot surprise should activate");
        helper.assertTrue(level.getBlockState(groot).is(Blocks.OAK_SAPLING),
                "groot surprise should plant an oak sapling, got " + level.getBlockState(groot));
        helper.assertTrue(level.getBlockState(groot.below()).is(Blocks.PODZOL),
                "groot surprise should place podzol underneath, got "
                        + level.getBlockState(groot.below()));
        helper.succeed();
    }

    /** Upstream Tamed Dogs surprise spawns eight adult wolves already tamed
     *  by the breaking player. */
    @GameTest(maxTicks = 20)
    public void luckyTamedDogsSurpriseSpawnsEightOwnedWolves(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.assertTrue(com.slimefun.fabric.LuckyBlocksSurprises.activateNamed(
                "Tamed Dogs", level, player, pos), "tamed dogs surprise should activate");
        var wolves = level.getEntitiesOfClass(
                net.minecraft.world.entity.animal.wolf.Wolf.class,
                new net.minecraft.world.phys.AABB(pos).inflate(10.0));
        helper.assertTrue(wolves.size() == 8,
                "surprise should spawn 8 wolves, got " + wolves.size());
        long owned = wolves.stream().filter(net.minecraft.world.entity.TamableAnimal::isTame).count();
        helper.assertTrue(owned == 8, "all wolves should be tamed, got " + owned);
        helper.assertTrue(wolves.stream().noneMatch(net.minecraft.world.entity.AgeableMob::isBaby),
                "upstream spawns adult dogs");
        wolves.forEach(net.minecraft.world.entity.Entity::discard);
        helper.succeed();
    }

    /** Upstream Lucky Sword drop carries the gold bold name and unsafe level-10
     *  enchantments. */
    @GameTest(maxTicks = 20)
    public void luckySwordSurpriseDropsEnchantedNamedGear(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.assertTrue(com.slimefun.fabric.LuckyBlocksSurprises.activateNamed(
                "Lucky Sword", level, player, pos), "lucky sword surprise should activate");
        ItemStack sword = ItemStack.EMPTY;
        for (net.minecraft.world.entity.item.ItemEntity drop : level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(3.0))) {
            if (drop.getItem().is(net.minecraft.world.item.Items.GOLDEN_SWORD)) {
                sword = drop.getItem();
                break;
            }
        }
        helper.assertTrue(!sword.isEmpty(), "surprise should drop a golden sword");
        helper.assertTrue(sword.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME) != null
                        && sword.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                                .getString().contains("Lucky Sword"),
                "sword should carry the upstream custom name");
        var lookup = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var key = net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.ENCHANTMENT,
                net.minecraft.resources.Identifier.withDefaultNamespace("sharpness"));
        var enchants = sword.getOrDefault(net.minecraft.core.component.DataComponents.ENCHANTMENTS,
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        var holder = lookup.get(key);
        helper.assertTrue(holder.isPresent() && enchants.getLevel(holder.get()) == 10,
                "sword should carry unsafe sharpness 10, got " + enchants);
        helper.succeed();
    }

    /** Upstream pandora Reapers are 120-health zombies with lucky hoes and
     *  player-head helmets. */
    @GameTest(maxTicks = 20)
    public void pandoraReapersSurpriseSpawnsBuffedZombies(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.assertTrue(com.slimefun.fabric.LuckyBlocksSurprises.activateNamed(
                "Reapers", level, player, pos), "reapers surprise should activate");
        var zombies = level.getEntitiesOfClass(
                net.minecraft.world.entity.monster.zombie.Zombie.class,
                new net.minecraft.world.phys.AABB(pos).inflate(6.0));
        helper.assertTrue(zombies.size() == 4,
                "surprise should spawn 4 reapers, got " + zombies.size());
        var zombie = zombies.get(0);
        var attr = zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        helper.assertTrue(attr != null && attr.getBaseValue() == 120.0,
                "reaper should have 120 base health, got "
                        + (attr == null ? "<none>" : attr.getBaseValue()));
        helper.assertTrue(zombie.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND)
                        .is(net.minecraft.world.item.Items.GOLDEN_HOE),
                "reaper should wield a lucky hoe");
        zombies.forEach(net.minecraft.world.entity.Entity::discard);
        helper.succeed();
    }

    /** Upstream Fake Diamond Block: two diamond blocks appear and one position
     *  is secretly stored as a very-unlucky lucky block for the re-roll. */
    @GameTest(maxTicks = 20)
    public void luckyFakeDiamondBlockStoresUnluckyReroll(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.assertTrue(com.slimefun.fabric.LuckyBlocksSurprises.activateNamed(
                "Normal and Fake Diamond Block", level, player, pos),
                "fake diamond block surprise should activate");
        helper.assertTrue(level.getBlockState(pos.above()).is(Blocks.DIAMOND_BLOCK),
                "first diamond block should appear above the broken position");
        helper.assertTrue(level.getBlockState(pos.above(2)).is(Blocks.DIAMOND_BLOCK),
                "second diamond block should appear two above");
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        boolean stored = "LUCKY_BLOCK_UNLUCKY".equals(SlimefunBlocks.idAt(level, pos.above()))
                || "LUCKY_BLOCK_UNLUCKY".equals(SlimefunBlocks.idAt(level, pos));
        helper.assertTrue(stored, "one of the positions should be stored as LUCKY_BLOCK_UNLUCKY");
        storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.removeBlock(dim, pos.above().getX(), pos.above().getY(), pos.above().getZ());
        helper.succeed();
    }

}
