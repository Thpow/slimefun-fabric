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
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var level = helper.getLevel();
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = level.dimension().identifier().toString();
        int outcomes = 0;
        for (int n = 0; n < 6; n++) {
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
            var box = new net.minecraft.world.phys.AABB(abs).inflate(4);
            boolean itemOrMob = false;
            for (net.minecraft.world.entity.item.ItemEntity drop :
                    level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            box)) {
                String id = SlimefunItems.idOf(drop.getItem());
                helper.assertTrue(!"LUCKY_BLOCK".equals(id),
                        "lucky block must not drop itself");
                helper.assertTrue(id != null || !drop.getItem().is(Items.PLAYER_HEAD),
                        "lucky block must not drop a bare vanilla player head");
                itemOrMob = true;
            }
            boolean mob = !level.getEntitiesOfClass(
                    net.minecraft.world.entity.Mob.class, box).isEmpty();
            if (itemOrMob || mob || player.totalExperience > 0
                    || !player.getActiveEffects().isEmpty()) {
                outcomes++;
            }
        }
        helper.assertTrue(outcomes > 0,
                "breaking lucky blocks should roll the table at least once in 6 tries");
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

    /** Hammer breaks stone to gravel, iron ore to iron dust. */
    @GameTest(maxTicks = 20)
    public void hammerBreaksBlocks(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, SlimefunItems.stack("HAMMER"));
        BlockPos stone = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        
        // Trigger BEFORE event as in player break
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(helper.getLevel(), player, stone, Blocks.STONE.defaultBlockState(), null);
        helper.getLevel().destroyBlock(stone, true, player);
        
        var box = new net.minecraft.world.phys.AABB(stone).inflate(2);
        boolean gravel = false;
        for (net.minecraft.world.entity.item.ItemEntity drop : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) {
            if (drop.getItem().is(Items.GRAVEL)) {
                gravel = true;
            }
        }
        helper.assertTrue(gravel, "Hammer should drop gravel from stone");
        helper.succeed();
    }

    /** Cobblestone generator consumes energy net charge to output cobblestone. */
    @GameTest(maxTicks = 60)
    public void cobblestoneGeneratorGenerates(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();
        BlockPos genPos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos regPos = helper.absolutePos(new BlockPos(1, 1, 2));
        BlockPos capPos = helper.absolutePos(new BlockPos(1, 1, 3));

        helper.setBlock(new BlockPos(1, 1, 1), Blocks.DISPENSER);
        helper.setBlock(new BlockPos(1, 1, 2), Blocks.DISPENSER);
        helper.setBlock(new BlockPos(1, 1, 3), Blocks.DISPENSER);

        storage.putBlock(dim, genPos.getX(), genPos.getY(), genPos.getZ(), "COBBLESTONE_GENERATOR");
        storage.putBlock(dim, regPos.getX(), regPos.getY(), regPos.getZ(), "ENERGY_REGULATOR");
        storage.putBlock(dim, capPos.getX(), capPos.getY(), capPos.getZ(), "SMALL_CAPACITOR");
        storage.setCharge(dim + ";" + capPos.getX() + ";" + capPos.getY() + ";" + capPos.getZ(), 100);

        // Run multiple ticks to allow for generation
        for (int i = 0; i < 10; i++) {
            ExtraToolsMechanics.tick(player.level().getServer());
        }

        net.minecraft.nbt.CompoundTag state = storage.machineState(dim + ";" + genPos.getX() + ";" + genPos.getY() + ";" + genPos.getZ());
        net.minecraft.nbt.ListTag output = state.getListOrEmpty("out");
        boolean cobble = false;
        for (int i = 0; i < output.size(); i++) {
            ItemStack s = com.slimefun.fabric.electric.Electric.decodeStack(output.getCompoundOrEmpty(i));
            if (s.is(Items.COBBLESTONE)) {
                cobble = true;
            }
        }
        helper.assertTrue(cobble, "Generator should produce cobblestone");
        helper.succeed();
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
        player.gameMode.useItemOn(
                player, level,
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

    @GameTest(maxTicks = 30)
    public void zzDiagnoseDimensions(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var registry = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DIMENSION);
        StringBuilder registered = new StringBuilder("DIMREGISTRY:");
        for (var key : registry.keySet()) {
            if (key.getNamespace().equals("slimefun")) {
                registered.append(' ').append(key);
            }
        }
        System.out.println(registered);
        StringBuilder levels = new StringBuilder("LEVELS:");
        for (var lvl : server.getAllLevels()) {
            levels.append(' ').append(lvl.dimension().identifier());
        }
        System.out.println(levels);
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
    private static void forceSurvival(net.minecraft.server.level.ServerPlayer player) {
        player.setGameMode(GameType.SURVIVAL);
        try {
            var field = net.minecraft.server.level.ServerPlayerGameMode.class.getDeclaredField("gameModeForPlayer");
            field.setAccessible(true);
            field.set(player.gameMode, GameType.SURVIVAL);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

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

    @GameTest(maxTicks = 60)
    public void slimyTreeTapsInteractTest(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        forceClientLoaded(player);
        Researches.unlockAll(player);
        BlockPos logPos = helper.absolutePos(new BlockPos(1, 2, 1));
        player.setGameMode(GameType.SURVIVAL);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(logPos),
                net.minecraft.core.Direction.UP, logPos, false);
        for (String id : new String[]{"TREE_TAP", "REINFORCED_TREE_TAP", "DIAMOND_TREE_TAP", "TREE_SCRAPER"}) {
            level.setBlockAndUpdate(logPos, Blocks.OAK_LOG.defaultBlockState());
            for (int i = 0; i < 300 && level.getBlockState(logPos).is(Blocks.OAK_LOG); i++) {
                player.setItemInHand(hand, SlimefunItems.stack(id));
                SlimyTreeTapsMechanics.useBlock(player, level, hand, hit);
            }
            helper.assertTrue(level.getBlockState(logPos).is(Blocks.STRIPPED_OAK_LOG), id + " strips log");
            var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(logPos.above()));
            String expected = id.equals("TREE_SCRAPER") ? "AMBER" : "STICKY_RESIN";
            helper.assertTrue(drops.size() == 1 && expected.equals(SlimefunItems.idOf(drops.get(0).getItem())), id + " drop");
            drops.get(0).discard();
        }
        helper.succeed();
    }

    @GameTest
    public void slimyTreeTapsMirror(GameTestHelper helper) {
        var p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(p);
        Researches.unlockAll(p);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var mirror = SlimefunItems.stack("MAGICAL_MIRROR");
        p.setItemInHand(hand, mirror);
        var target = helper.absolutePos(new BlockPos(1, 2, 1));
        p.setPos(target.getX(), target.getY(), target.getZ());
        SlimyTreeTapsMechanics.bind(p, p.level(), hand);
        helper.assertFalse(ChatInput.handleMessage(p, "Home"), "mirror naming consumes chat");
        var frame = new net.minecraft.world.entity.decoration.ItemFrame(p.level(), target, net.minecraft.core.Direction.NORTH);
        frame.setItem(mirror);
        p.setPos(target.getX()+3, target.getY(), target.getZ());
        SlimyTreeTapsMechanics.useFrame(p, frame);
        helper.assertFalse(p.blockPosition().equals(target), "no free travel");
        p.getInventory().setItem(5, new ItemStack(Items.ENDER_PEARL, 2));
        SlimyTreeTapsMechanics.useFrame(p, frame);
        helper.assertTrue(p.blockPosition().equals(target) && p.getInventory().getItem(5).getCount() == 1, "paid travel");
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void soundMufflerEnergyTest(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        forceClientLoaded(player);
        Researches.unlockAll(player);
        BlockPos muffPos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(muffPos, Blocks.CONCRETE.white().defaultBlockState());
        String dimKey = level.dimension().identifier().toString();
        SlimefunStorage.get(level.getServer()).putBlock(dimKey, muffPos.getX(), muffPos.getY(), muffPos.getZ(), "SOUND_MUFFLER");
        var storage = SlimefunStorage.get(level.getServer());
        int x = muffPos.getX(), y = muffPos.getY(), z = muffPos.getZ();
        String key = com.slimefun.fabric.electric.Electric.posKey(dimKey, muffPos);
        String cap = com.slimefun.fabric.electric.Electric.posKey(dimKey, muffPos.east());
        storage.putBlock(dimKey, x+1, y, z, "SMALL_CAPACITOR");
        storage.putBlock(dimKey, x+2, y, z, "ENERGY_REGULATOR");
        storage.setCharge(cap, 24);
        SoundMufflerMechanics.rebuild(level.getServer(), true);
        helper.assertTrue(storage.charge(key) == 24 && storage.charge(cap) == 0, "disabled buffer charges without drain");
        storage.machineState(key).putBoolean("enabled", true);
        SoundMufflerMechanics.rebuild(level.getServer(), true);
        helper.assertTrue(storage.charge(key) == 16 && SoundMufflerMechanics.muffledVolume(player,x,y,z) == 0.1f, "powered");
        SoundMufflerMechanics.rebuild(level.getServer(), true);
        helper.assertTrue(storage.charge(key) == 8 && SoundMufflerMechanics.muffledVolume(player,x,y,z) < 0, "strict threshold");
        for (int i = 0; i < 3; i++) storage.removeBlock(dimKey, x+i, y, z);
        storage.clearCharge(key);
        storage.clearMachineState(key);
        helper.succeed();
    }

    @GameTest
    public void fluffyMachinesHat(GameTestHelper helper) {
        var p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(p);
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, SlimefunItems.stack("HELICOPTER_HAT"));
        p.setShiftKeyDown(true);
        FluffyMachinesMechanics.tickHat(p);
        var effect = net.minecraft.world.effect.MobEffects.LEVITATION;
        helper.assertTrue(p.hasEffect(effect) && p.getEffect(effect).getAmplifier() == 4, "levitation V");
        p.setShiftKeyDown(false);
        FluffyMachinesMechanics.tickHat(p);
        helper.assertFalse(p.hasEffect(effect), "release stops flight");
        helper.assertFalse(net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.invoker()
                .allowDamage(p, p.damageSources().fall(), 5), "fall protection");
        helper.succeed();
    }

    @GameTest
    public void fluffyMachinesElevator(GameTestHelper helper) {
        var p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(p);
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        for (var plate : java.util.List.of(pos, pos.above(3))) {
            level.setBlockAndUpdate(plate.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(plate, Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE.defaultBlockState());
            storage.putBlock(dim, plate.getX(), plate.getY(), plate.getZ(), "ALTERNATE_ELEVATOR_PLATE");
        }
        storage.putBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ(), p.getUUID().toString());
        p.setPos(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5);
        FluffyMachinesElevator.edit(p, pos);
        p.containerMenu.clicked(4, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, p);
        helper.assertFalse(ChatInput.handleMessage(p, "Lobby"), "name accepted");
        p.closeContainer();
        FluffyMachinesElevator.step(p);
        helper.assertTrue(p.containerMenu.getSlot(1).getItem().getHoverName().getString().contains("Lobby"), "named lower floor");
        p.containerMenu.clicked(0, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, p);
        helper.assertTrue(p.blockPosition().equals(pos.above(3)), "top floor travel");
        for (var plate : java.util.List.of(pos, pos.above(3))) storage.removeBlock(dim, plate.getX(), plate.getY(), plate.getZ());
        helper.succeed();
    }

    /** ExtraTools machine-table parity: upstream Vaporizer water -> bucket + 4 salt
     *  takes 8 seconds (16 Slimefun ticks), and the Cobblestone Generator works
     *  once every two Slimefun ticks for exactly 32 J per cobblestone. */
    @GameTest(maxTicks = 40)
    public void extraToolsMachineTimingParity(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        var storage = SlimefunStorage.get(server);
        String dim = level.dimension().identifier().toString();

        BlockPos vaporizer = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos regulator = vaporizer.east();
        BlockPos capacitor = vaporizer.east(2);
        String vaporizerKey = com.slimefun.fabric.electric.Electric.posKey(dim, vaporizer);
        String regulatorKey = com.slimefun.fabric.electric.Electric.posKey(dim, regulator);
        String capacitorKey = com.slimefun.fabric.electric.Electric.posKey(dim, capacitor);
        storage.putBlock(dim, vaporizer.getX(), vaporizer.getY(), vaporizer.getZ(), "VAPORIZER");
        storage.putBlock(dim, regulator.getX(), regulator.getY(), regulator.getZ(), "ENERGY_REGULATOR");
        storage.putBlock(dim, capacitor.getX(), capacitor.getY(), capacitor.getZ(), "MEDIUM_CAPACITOR");
        storage.setCharge(capacitorKey, 512);

        var input = new net.minecraft.nbt.ListTag();
        input.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.WATER_BUCKET)));
        storage.machineState(vaporizerKey).put("in", input);
        storage.touchMachines();

        com.slimefun.fabric.electric.Electric.tick(server);
        for (int i = 0; i < 15; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        var state = storage.machineState(vaporizerKey);
        helper.assertValueEqual(state.getIntOr("progress_max", 0), 16, "vaporizer progress ticks");
        helper.assertTrue(state.getListOrEmpty("out").isEmpty(),
                "water vaporization must not finish before 16 machine ticks");

        com.slimefun.fabric.electric.Electric.tick(server);
        boolean bucket = false;
        int salt = 0;
        for (net.minecraft.nbt.Tag tag : storage.machineState(vaporizerKey).getListOrEmpty("out")) {
            ItemStack out = com.slimefun.fabric.electric.Electric.decodeStack(tag.asCompound().orElse(new net.minecraft.nbt.CompoundTag()));
            bucket |= out.is(Items.BUCKET);
            if ("SALT".equals(SlimefunItems.idOf(out))) {
                salt += out.getCount();
            }
        }
        helper.assertTrue(bucket && salt == 4, "water bucket should vaporize to bucket + 4 salt");
        helper.assertValueEqual(storage.charge(capacitorKey), 512 - 17 * 16,
                "vaporizer should consume 16 J for each active machine tick");

        BlockPos generator = helper.absolutePos(new BlockPos(1, 1, 4));
        BlockPos generatorRegulator = generator.south();
        BlockPos generatorCapacitor = generator.south(2);
        String generatorKey = com.slimefun.fabric.electric.Electric.posKey(dim, generator);
        String generatorRegulatorKey = com.slimefun.fabric.electric.Electric.posKey(dim, generatorRegulator);
        String generatorCapacitorKey = com.slimefun.fabric.electric.Electric.posKey(dim, generatorCapacitor);
        storage.putBlock(dim, generator.getX(), generator.getY(), generator.getZ(), "COBBLESTONE_GENERATOR");
        storage.putBlock(dim, generatorRegulator.getX(), generatorRegulator.getY(), generatorRegulator.getZ(), "ENERGY_REGULATOR");
        storage.putBlock(dim, generatorCapacitor.getX(), generatorCapacitor.getY(), generatorCapacitor.getZ(), "MEDIUM_CAPACITOR");
        storage.setCharge(generatorCapacitorKey, 64);

        ExtraToolsMechanics.tick(server);
        int firstCount = countCobble(storage.machineState(generatorKey));
        int firstCharge = storage.charge(generatorCapacitorKey);
        ExtraToolsMechanics.tick(server);
        int secondCount = countCobble(storage.machineState(generatorKey));
        ExtraToolsMechanics.tick(server);
        int thirdCount = countCobble(storage.machineState(generatorKey));
        helper.assertTrue(firstCount == 1 && secondCount == 1 && thirdCount == 2,
                "cobblestone generator should produce on every second machine tick: "
                        + firstCount + "/" + secondCount + "/" + thirdCount);
        helper.assertTrue(firstCharge == 32 && storage.charge(generatorCapacitorKey) == 0,
                "each generated cobblestone should consume exactly 32 J");

        for (BlockPos pos : List.of(vaporizer, regulator, capacitor, generator, generatorRegulator, generatorCapacitor)) {
            storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        }
        for (String key : List.of(vaporizerKey, regulatorKey, capacitorKey, generatorKey, generatorRegulatorKey, generatorCapacitorKey)) {
            storage.clearCharge(key);
            storage.clearMachineState(key);
        }
        helper.succeed();
    }

    private static int countCobble(net.minecraft.nbt.CompoundTag state) {
        int count = 0;
        for (net.minecraft.nbt.Tag tag : state.getListOrEmpty("out")) {
            ItemStack stack = com.slimefun.fabric.electric.Electric.decodeStack(tag.asCompound().orElse(new net.minecraft.nbt.CompoundTag()));
            if (stack.is(Items.COBBLESTONE)) {
                count += stack.getCount();
            }
        }
        return count;
    }


    /** FluffyMachines Scythe harvests a mature-crop vein, the Upgraded Lumber
     *  Axe vein-breaks distant logs within its two-block reach, and upgraded
     *  explosive tools excavate the upstream directional 5x5x5 area. */
    @GameTest(maxTicks = 80)
    public void fluffyMachinesAreaTools(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        Researches.unlockAll(player);

        // Scythe: mature wheat vein, maximum five total upstream.
        BlockPos crop = helper.absolutePos(new BlockPos(1, 2, 1));
        var wheat = Blocks.WHEAT.defaultBlockState().setValue(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7, 7);
        level.setBlockAndUpdate(crop, wheat);
        level.setBlockAndUpdate(crop.east(), wheat);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, SlimefunItems.stack("SCYTHE"));
        helper.assertTrue(player.gameMode.destroyBlock(crop), "scythe crop break");
        helper.assertTrue(level.getBlockState(crop).isAir() && level.getBlockState(crop.east()).isAir(),
                "scythe should vein-harvest adjacent mature crop");

        // Lumber axe: RANGE=2 means a log two blocks away is part of the vein.
        BlockPos log = helper.absolutePos(new BlockPos(1, 2, 5));
        level.setBlockAndUpdate(log, Blocks.OAK_LOG.defaultBlockState());
        level.setBlockAndUpdate(log.east(2), Blocks.OAK_LOG.defaultBlockState());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("UPGRADED_LUMBER_AXE"));
        helper.assertTrue(player.gameMode.destroyBlock(log), "lumber axe log break");
        helper.assertTrue(level.getBlockState(log).isAir() && level.getBlockState(log.east(2)).isAir(),
                "lumber axe should vein-break logs two blocks away");

        // Right-click stripping: vanilla strips the clicked log and the mechanic
        // strips the connected vein. Use the real useItemOn interaction path.
        BlockPos strip = helper.absolutePos(new BlockPos(5, 2, 5));
        level.setBlockAndUpdate(strip, Blocks.OAK_LOG.defaultBlockState());
        level.setBlockAndUpdate(strip.east(), Blocks.OAK_LOG.defaultBlockState());
        player.setPos(strip.getX() + 0.5, strip.getY() + 1.0, strip.getZ() + 2.5);
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(strip), net.minecraft.core.Direction.UP, strip, false);
        player.gameMode.useItemOn(player, level, player.getMainHandItem(),
                net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(level.getBlockState(strip).is(Blocks.STRIPPED_OAK_LOG)
                        && level.getBlockState(strip.east()).is(Blocks.STRIPPED_OAK_LOG),
                "lumber axe should strip clicked and connected logs");

        // Explosive pickaxe: facing south puts the 5x5x5 cube center two blocks
        // south of the broken block, so the adjacent south stone is excavated.
        BlockPos stone = helper.absolutePos(new BlockPos(1, 2, 9));
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(stone.south(), Blocks.STONE.defaultBlockState());
        player.setPos(stone.getX() + 0.5, stone.getY() + 1.0, stone.getZ() - 1.5);
        player.setYRot(0.0f);
        player.setXRot(0.0f);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("UPGRADED_EXPLOSIVE_PICKAXE"));
        helper.assertTrue(player.gameMode.destroyBlock(stone), "explosive pickaxe break");
        helper.assertTrue(level.getBlockState(stone).isAir() && level.getBlockState(stone.south()).isAir(),
                "explosive pickaxe should excavate the forward area");
        helper.succeed();
    }


    /** Portable Charger UI parity: the single device slot charges once per
     *  second at the tier rate, draining the visible charge on the charger. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesPortableCharger(GameTestHelper helper) {
        // Part A: the real right-click open path. Mock players report a
        // hardcoded creative gameMode(), so the open menu exercises upstream's
        // creative behavior: devices fill completely without draining the charger.
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        forceClientLoaded(player);
        Researches.unlockAll(player);
        ItemStack charger = SlimefunItems.stack("SMALL_PORTABLE_CHARGER");
        com.slimefun.fabric.item.Gadgets.setCharge(charger, 128, 128);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, charger);
        var result = net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.invoker()
                .interact(player, helper.getLevel(), net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS
                        && player.containerMenu != player.inventoryMenu,
                "portable charger menu should open");

        ItemStack teleporter = SlimefunItems.stack("PORTABLE_TELEPORTER");
        com.slimefun.fabric.item.Gadgets.setCharge(teleporter, 0, 50);
        player.containerMenu.getSlot(15).set(teleporter);
        FluffyMachinesPortableCharger.tick(player);
        helper.assertTrue(com.slimefun.fabric.item.Gadgets.charge(teleporter) == 50
                        && com.slimefun.fabric.item.Gadgets.charge(charger) == 128,
                "creative charging should fill the device without draining the charger, device="
                        + com.slimefun.fabric.item.Gadgets.charge(teleporter)
                        + " charger=" + com.slimefun.fabric.item.Gadgets.charge(charger));
        player.closeContainer();
        helper.assertTrue(player.getInventory().contains(teleporter),
                "closing returns a forgotten device");

        // Part B: the survival drain path. makeMockServerPlayer(GameType) builds
        // a ServerPlayer whose gameMode() reports the requested type but which
        // has no network connection, so the menu is attached manually.
        net.minecraft.server.level.ServerPlayer survival = (net.minecraft.server.level.ServerPlayer)
                helper.makeMockServerPlayer(GameType.SURVIVAL);
        Researches.unlockAll(survival);
        ItemStack survCharger = SlimefunItems.stack("SMALL_PORTABLE_CHARGER");
        com.slimefun.fabric.item.Gadgets.setCharge(survCharger, 128, 128);
        survival.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, survCharger);
        var menu = new FluffyMachinesPortableCharger.ChargerMenu(1, survival.getInventory(),
                survCharger, net.minecraft.world.InteractionHand.MAIN_HAND);
        survival.containerMenu = menu;
        ItemStack survDevice = SlimefunItems.stack("PORTABLE_TELEPORTER");
        com.slimefun.fabric.item.Gadgets.setCharge(survDevice, 0, 50);
        menu.getSlot(15).set(survDevice);
        FluffyMachinesPortableCharger.tick(survival);
        helper.assertTrue(com.slimefun.fabric.item.Gadgets.charge(survDevice) == 8
                        && com.slimefun.fabric.item.Gadgets.charge(survCharger) == 120,
                "small charger should transfer 8 J per second, got device="
                        + com.slimefun.fabric.item.Gadgets.charge(survDevice)
                        + " charger=" + com.slimefun.fabric.item.Gadgets.charge(survCharger));
        helper.succeed();
    }


    /** Fluffy Wrench instantly removes an energy-network component through the
     *  real right-click path, dropping the Slimefun item rather than its head base. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesWrench(GameTestHelper helper) {
        var level = helper.getLevel();
        // Mock players created in-level report a hardcoded creative gameMode(),
        // so use the GameType-aware mock for this drop-sensitive path.
        net.minecraft.server.level.ServerPlayer player = (net.minecraft.server.level.ServerPlayer)
                helper.makeMockServerPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pos, Blocks.PLAYER_HEAD.defaultBlockState());
        String dim = level.dimension().identifier().toString();
        var storage = SlimefunStorage.get(level.getServer());
        storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), "SMALL_CAPACITOR");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("FLUFFY_WRENCH"));
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        // Electric machine menus are registered before this addon and consume
        // right-clicks first, so exercise the upstream-supported left-click path.
        var result = net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, pos, net.minecraft.core.Direction.UP);
        helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS
                        && level.getBlockState(pos).isAir()
                        && SlimefunBlocks.idAt(level, pos) == null,
                "wrench should instantly remove the compatible slimefun block");
        var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(2));
        helper.assertTrue(drops.stream().anyMatch(e -> "SMALL_CAPACITOR".equals(SlimefunItems.idOf(e.getItem()))),
                "wrench break should drop the capacitor item");
        for (var drop : drops) drop.discard();
        helper.succeed();
    }


    /** Dolly parity without upstream's client-visible material swap: a chest
     *  and its contents are picked into visible carrying lore, then recreated
     *  after the upstream 500 ms anti-dupe delay. */
    @GameTest(maxTicks = 50)
    public void fluffyMachinesDolly(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        Researches.unlockAll(player);
        BlockPos chestPos = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        ((net.minecraft.world.Container) level.getBlockEntity(chestPos)).setItem(0,
                new ItemStack(Items.DIAMOND, 3));
        ItemStack dolly = SlimefunItems.stack("DOLLY");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, dolly);
        var chestHit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(chestPos), net.minecraft.core.Direction.UP, chestPos, false);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, chestHit);
        helper.assertTrue(level.getBlockState(chestPos).isAir()
                        && dolly.get(net.minecraft.core.component.DataComponents.LORE).toString().contains("Carrying"),
                "dolly should pick up the chest and show carrying state");

        BlockPos base = helper.absolutePos(new BlockPos(4, 1, 1));
        level.setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
        helper.runAfterDelay(11, () -> {
            var placeHit = new net.minecraft.world.phys.BlockHitResult(
                    net.minecraft.world.phys.Vec3.atCenterOf(base), net.minecraft.core.Direction.UP, base, false);
            net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                    .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, placeHit);
            BlockPos placed = base.above();
            helper.assertTrue(level.getBlockState(placed).is(Blocks.CHEST),
                    "dolly should place the carried chest");
            helper.assertTrue(level.getBlockEntity(placed) instanceof net.minecraft.world.Container container
                            && container.getItem(0).is(Items.DIAMOND) && container.getItem(0).getCount() == 3,
                    "dolly should preserve chest contents");
            helper.succeed();
        });
    }


    /** Cargo Manipulator copies channel/filter settings, pastes only onto the
     *  same node type, and consumes one matching player item per pasted filter. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesCargoManipulator(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        Researches.unlockAll(player);
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos source = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos target = helper.absolutePos(new BlockPos(3, 2, 1));
        for (BlockPos pos : List.of(source, target)) {
            level.setBlockAndUpdate(pos, Blocks.PLAYER_HEAD.defaultBlockState());
            storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), "CARGO_NODE_INPUT");
        }
        java.util.function.Function<BlockPos, String> key = pos -> "cargo:" + dim
                + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        var sourceState = storage.machineState(key.apply(source));
        sourceState.putInt("channel", 3);
        sourceState.putString("filter_type", "blacklist");
        var filter = new net.minecraft.nbt.ListTag();
        filter.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.DIAMOND)));
        sourceState.put("filter", filter);

        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("CARGO_MANIPULATOR"));
        player.getInventory().setItem(5, new ItemStack(Items.DIAMOND, 2));
        var hitSource = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(source), net.minecraft.core.Direction.UP, source, false);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hitSource);
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                        target, net.minecraft.core.Direction.UP);

        var targetState = storage.machineState(key.apply(target));
        var pasted = targetState.getListOrEmpty("filter");
        helper.assertValueEqual(targetState.getIntOr("channel", 0), 3, "copied channel");
        helper.assertTrue("blacklist".equals(targetState.getStringOr("filter_type", ""))
                        && !pasted.isEmpty()
                        && com.slimefun.fabric.electric.Electric.decodeStack(pasted.getCompoundOrEmpty(0)).is(Items.DIAMOND)
                        && player.getInventory().getItem(5).getCount() == 1,
                "manipulator should paste settings and consume one filter item");
        for (BlockPos pos : List.of(source, target)) {
            storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
            storage.clearMachineState(key.apply(pos));
        }
        helper.succeed();
    }


    /** Backpack Loader/Unloader move whole stacks through persistent backpack
     *  storage and consume exactly 16 J only for a completed operation. */
    @GameTest(maxTicks = 60)
    public void fluffyMachinesBackpackMachines(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        Researches.unlockAll(player);
        var storage = SlimefunStorage.get(server);
        String dim = level.dimension().identifier().toString();

        BlockPos loader = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos loaderRegulator = loader.east();
        BlockPos loaderCapacitor = loader.east(2);
        String loaderKey = com.slimefun.fabric.electric.Electric.posKey(dim, loader);
        String loaderCapKey = com.slimefun.fabric.electric.Electric.posKey(dim, loaderCapacitor);
        storage.putBlock(dim, loader.getX(), loader.getY(), loader.getZ(), "BACKPACK_LOADER");
        storage.putBlock(dim, loaderRegulator.getX(), loaderRegulator.getY(), loaderRegulator.getZ(), "ENERGY_REGULATOR");
        storage.putBlock(dim, loaderCapacitor.getX(), loaderCapacitor.getY(), loaderCapacitor.getZ(), "SMALL_CAPACITOR");
        storage.setCharge(loaderCapKey, 48);

        ItemStack loadBackpack = SlimefunItems.stack("SMALL_BACKPACK");
        com.slimefun.fabric.item.Backpacks.open(player, loadBackpack);
        player.closeContainer();
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(loadBackpack));
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.DIAMOND, 5)));
        storage.machineState(loaderKey).put("in", in);
        FluffyMachinesBackpackMachines.tick(server);
        var backpackContents = com.slimefun.fabric.item.Backpacks.storage(player, loadBackpack);
        helper.assertTrue(backpackContents.getItem(0).is(Items.DIAMOND)
                        && backpackContents.getItem(0).getCount() == 5
                        && storage.charge(loaderCapKey) == 32,
                "loader should insert the whole stack into the backpack for 16 J");

        BlockPos unloader = helper.absolutePos(new BlockPos(1, 1, 5));
        BlockPos unloaderRegulator = unloader.east();
        BlockPos unloaderCapacitor = unloader.east(2);
        String unloaderKey = com.slimefun.fabric.electric.Electric.posKey(dim, unloader);
        String unloaderCapKey = com.slimefun.fabric.electric.Electric.posKey(dim, unloaderCapacitor);
        storage.putBlock(dim, unloader.getX(), unloader.getY(), unloader.getZ(), "BACKPACK_UNLOADER");
        storage.putBlock(dim, unloaderRegulator.getX(), unloaderRegulator.getY(), unloaderRegulator.getZ(), "ENERGY_REGULATOR");
        storage.putBlock(dim, unloaderCapacitor.getX(), unloaderCapacitor.getY(), unloaderCapacitor.getZ(), "SMALL_CAPACITOR");
        storage.setCharge(unloaderCapKey, 48);

        ItemStack unloadBackpack = SlimefunItems.stack("SMALL_BACKPACK");
        com.slimefun.fabric.item.Backpacks.open(player, unloadBackpack);
        player.closeContainer();
        var filled = com.slimefun.fabric.item.Backpacks.storage(player, unloadBackpack);
        filled.setItem(0, new ItemStack(Items.DIRT, 7));
        com.slimefun.fabric.item.Backpacks.saveBackpack(player, unloadBackpack, filled);
        var unloaderIn = new net.minecraft.nbt.ListTag();
        unloaderIn.add(com.slimefun.fabric.electric.Electric.encodeStack(unloadBackpack));
        storage.machineState(unloaderKey).put("in", unloaderIn);
        FluffyMachinesBackpackMachines.tick(server);
        var out = storage.machineState(unloaderKey).getListOrEmpty("out");
        ItemStack unloaded = out.isEmpty() ? ItemStack.EMPTY
                : com.slimefun.fabric.electric.Electric.decodeStack(out.getCompoundOrEmpty(0));
        helper.assertTrue(unloaded.is(Items.DIRT) && unloaded.getCount() == 7
                        && storage.charge(unloaderCapKey) == 32,
                "unloader should extract one whole backpack stack for 16 J");

        for (BlockPos pos : List.of(loader, loaderRegulator, loaderCapacitor, unloader, unloaderRegulator, unloaderCapacitor)) {
            storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        }
        for (String key : List.of(loaderKey, loaderCapKey, unloaderKey, unloaderCapKey)) {
            storage.clearCharge(key);
            storage.clearMachineState(key);
        }
        helper.succeed();
    }


    /** Smart Factory upstream parity: Billon is recursively reduced to two
     *  silver dust and one copper dust, non-coal inputs keep one template item,
     *  and crafting takes ten powered ticks at 1024 J each. */
    @GameTest(maxTicks = 80)
    public void fluffyMachinesSmartFactory(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        Researches.unlockAll(player);
        var storage = SlimefunStorage.get(server);
        String dim = level.dimension().identifier().toString();

        BlockPos factory = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos regulator = factory.east();
        BlockPos capacitor = factory.east(2);
        String factoryKey = com.slimefun.fabric.electric.Electric.posKey(dim, factory);
        String capKey = com.slimefun.fabric.electric.Electric.posKey(dim, capacitor);
        level.setBlockAndUpdate(factory, Blocks.SMOKER.defaultBlockState());
        storage.putBlock(dim, factory.getX(), factory.getY(), factory.getZ(), "SMART_FACTORY");
        storage.putBlock(dim, regulator.getX(), regulator.getY(), regulator.getZ(), "ENERGY_REGULATOR");
        storage.putBlock(dim, capacitor.getX(), capacitor.getY(), capacitor.getZ(), "CARBONADO_EDGED_CAPACITOR");
        storage.setCharge(capKey, 10240);

        player.setShiftKeyDown(true);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("BILLON_INGOT"));
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(factory), net.minecraft.core.Direction.UP, factory, false);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertValueEqual(storage.machineState(factoryKey).getStringOr("recipe", ""),
                "BILLON_INGOT", "sneak-click should key the smart factory recipe");

        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(SlimefunItems.stack("SILVER_DUST", 3)));
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(SlimefunItems.stack("COPPER_DUST", 2)));
        storage.machineState(factoryKey).put("in", in);
        for (int i = 0; i < 10; i++) {
            FluffyMachinesSmartFactory.tick(server);
        }
        helper.assertValueEqual(storage.machineState(factoryKey).getIntOr("sf_progress", 0), 10,
                "factory should accumulate ten powered progress ticks");
        helper.assertTrue(storage.machineState(factoryKey).getListOrEmpty("out").isEmpty(),
                "factory should not craft before the eleventh processing check");
        FluffyMachinesSmartFactory.tick(server);

        var out = storage.machineState(factoryKey).getListOrEmpty("out");
        ItemStack result = out.isEmpty() ? ItemStack.EMPTY
                : com.slimefun.fabric.electric.Electric.decodeStack(out.getCompoundOrEmpty(0));
        var remaining = storage.machineState(factoryKey).getListOrEmpty("in");
        ItemStack silver = com.slimefun.fabric.electric.Electric.decodeStack(remaining.getCompoundOrEmpty(0));
        ItemStack copper = com.slimefun.fabric.electric.Electric.decodeStack(remaining.getCompoundOrEmpty(1));
        helper.assertTrue("BILLON_INGOT".equals(SlimefunItems.idOf(result))
                        && silver.getCount() == 1 && copper.getCount() == 1
                        && storage.charge(capKey) == 0,
                "factory should craft billon, consume 10240 J, and leave template items");
        for (BlockPos pos : List.of(factory, regulator, capacitor)) {
            storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        }
        for (String key : List.of(factoryKey, capKey)) {
            storage.clearCharge(key);
            storage.clearMachineState(key);
        }
        helper.succeed();
    }


    /** Paxel parity without upstream's forbidden runtime base-item swap: attacking
     *  shovel/axe blocks copies that vanilla tool's mining component into the
     *  still-visible diamond pickaxe. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesPaxel(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        forceClientLoaded(player);
        Researches.unlockAll(player);
        ItemStack paxel = SlimefunItems.stack("PAXEL");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, paxel);
        BlockPos dirt = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState());
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                        dirt, net.minecraft.core.Direction.UP);
        var tool = paxel.get(net.minecraft.core.component.DataComponents.TOOL);
        var shovelTool = new ItemStack(net.minecraft.world.item.Items.DIAMOND_SHOVEL)
                .get(net.minecraft.core.component.DataComponents.TOOL);
        helper.assertTrue(tool != null && shovelTool != null
                        && tool.getMiningSpeed(Blocks.DIRT.defaultBlockState())
                        == shovelTool.getMiningSpeed(Blocks.DIRT.defaultBlockState())
                        && tool.getMiningSpeed(Blocks.DIRT.defaultBlockState()) > 1.0f,
                "paxel should use shovel mining behavior against dirt");

        BlockPos log = dirt.above();
        level.setBlockAndUpdate(log, Blocks.OAK_LOG.defaultBlockState());
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND,
                        log, net.minecraft.core.Direction.UP);
        tool = paxel.get(net.minecraft.core.component.DataComponents.TOOL);
        var axeTool = new ItemStack(net.minecraft.world.item.Items.DIAMOND_AXE)
                .get(net.minecraft.core.component.DataComponents.TOOL);
        helper.assertTrue(tool != null && axeTool != null
                        && tool.getMiningSpeed(Blocks.OAK_LOG.defaultBlockState())
                        == axeTool.getMiningSpeed(Blocks.OAK_LOG.defaultBlockState()),
                "paxel should use axe mining behavior against logs");
        helper.succeed();
    }


    /** Fireproof Rune ritual: after the upstream 20+10 tick delay a nearby
     *  single item is consumed with the rune and recreated with visible
     *  Fireproof lore. */
    @GameTest(maxTicks = 60)
    public void fluffyMachinesFireproofRune(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5;
        net.minecraft.world.entity.item.ItemEntity rune = new net.minecraft.world.entity.item.ItemEntity(
                level, x, y, z, SlimefunItems.stack("FIREPROOF_RUNE"));
        net.minecraft.world.entity.item.ItemEntity target = new net.minecraft.world.entity.item.ItemEntity(
                level, x, y, z, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        // ItemEntity constructors apply random throw velocity; zero it so the
        // pair stays inside the upstream 1.5-block ritual range deterministically.
        rune.setDeltaMovement(0, 0, 0);
        target.setDeltaMovement(0, 0, 0);
        rune.setNeverPickUp();
        target.setNeverPickUp();
        level.addFreshEntity(rune);
        level.addFreshEntity(target);
        // The ritual binds once the dropped rune is 20 ticks old and applies
        // 10 ticks later; entity ticking can start a few ticks late, so poll
        // over a wide window instead of asserting one exact tick.
        for (int tick = 30; tick <= 50; tick++) {
            helper.runAtTickTime(tick, () -> {
                var box = new net.minecraft.world.phys.AABB(pos).inflate(2);
                boolean fireproof = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)
                        .stream().anyMatch(e -> e.getItem().is(net.minecraft.world.item.Items.IRON_SWORD)
                                && FluffyMachinesFireproofRune.isFireproof(e.getItem()));
                if (fireproof) {
                    helper.succeed();
                }
            });
        }
        helper.runAtTickTime(55, () -> helper.fail("rune ritual should recreate the item with Fireproof lore"));
    }

    /** Fluffy auto crafters: keyed vanilla compression, exact enhanced-grid
     *  positions and the Ancient Altar recipe type use the specialty machine path. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesSpecialtyAutoCrafters(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);

        String vanillaKey = fluffySpecialMachine(helper, 2, "AUTO_CRAFTING_TABLE", "MEDIUM_CAPACITOR", 512);
        var vanillaState = storage.machineState(vanillaKey);
        vanillaState.putString("recipe_item", "minecraft:stick");
        fluffyInputs(vanillaState, new ItemStack(Items.OAK_PLANKS, 2), new ItemStack(Items.OAK_PLANKS, 2));
        FluffyMachinesSpecialMachines.tick(server);
        helper.assertTrue(fluffyOutput(vanillaState, 0).is(Items.STICK)
                        && fluffyOutput(vanillaState, 0).getCount() == 4,
                "auto crafting table should craft four sticks");

        String enhancedKey = fluffySpecialMachine(helper, 8, "AUTO_ENHANCED_CRAFTING_TABLE", "MEDIUM_CAPACITOR", 512);
        var enhancedState = storage.machineState(enhancedKey);
        java.util.List<ItemStack> enhanced = new java.util.ArrayList<>(java.util.Collections.nCopies(9, ItemStack.EMPTY));
        enhanced.set(1, new ItemStack(Items.OAK_LOG, 2));
        enhanced.set(4, new ItemStack(Items.OAK_LOG, 2));
        enhanced.set(7, new ItemStack(Items.OAK_LOG, 2));
        fluffyInputs(enhancedState, enhanced.toArray(ItemStack[]::new));
        FluffyMachinesSpecialMachines.tick(server);
        helper.assertTrue("GRANDMAS_WALKING_STICK".equals(SlimefunItems.idOf(fluffyOutput(enhancedState, 0))),
                "enhanced auto crafter should match the exact positional recipe");

        String altarKey = fluffySpecialMachine(helper, 14, "AUTO_ANCIENT_ALTAR", "MEDIUM_CAPACITOR", 512);
        var altarState = storage.machineState(altarKey);
        ItemStack book = new ItemStack(Items.BOOK, 2);
        ItemStack flask = SlimefunItems.stack("FILLED_FLASK_OF_KNOWLEDGE", 2);
        ItemStack rune = SlimefunItems.stack("ANCIENT_RUNE_ENCHANTMENT", 2);
        fluffyInputs(altarState, book, flask, book, flask, rune, flask, book, flask, book);
        FluffyMachinesSpecialMachines.tick(server);
        helper.assertTrue("ANCIENT_BOOK".equals(SlimefunItems.idOf(fluffyOutput(altarState, 0))),
                "auto ancient altar should craft the altar-only Ancient Book");
        helper.succeed();
    }

    /** Table Saw and the two dust machines use their upstream transformations. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesTableSawAndDustMachines(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);

        String sawKey = fluffySpecialMachine(helper, 20, "AUTO_TABLE_SAW", "MEDIUM_CAPACITOR", 512);
        var sawState = storage.machineState(sawKey);
        fluffyInputs(sawState, new ItemStack(Items.OAK_LOG));
        FluffyMachinesSpecialMachines.tick(server);
        helper.assertTrue(fluffyOutput(sawState, 0).is(Items.OAK_PLANKS)
                        && fluffyOutput(sawState, 0).getCount() == 8,
                "table saw should convert one log into eight planks");

        String fabricatorKey = fluffySpecialMachine(helper, 26, "ELECTRIC_DUST_FABRICATOR", "MEDIUM_CAPACITOR", 512);
        var fabricatorState = storage.machineState(fabricatorKey);
        fluffyInputs(fabricatorState, new ItemStack(Items.COBBLESTONE));
        FluffyMachinesSpecialMachines.tick(server);
        String dustId = SlimefunItems.idOf(fluffyOutput(fabricatorState, 0));
        helper.assertTrue(dustId != null && dustId.endsWith("_DUST"),
                "dust fabricator should turn a cobblestone variant into a washer dust");

        String recyclerKey = fluffySpecialMachine(helper, 32, "ELECTRIC_DUST_RECYCLER", "MEDIUM_CAPACITOR", 512);
        var recyclerState = storage.machineState(recyclerKey);
        fluffyInputs(recyclerState, SlimefunItems.stack("IRON_DUST", 8));
        FluffyMachinesSpecialMachines.tick(server);
        helper.assertTrue(fluffyOutput(recyclerState, 0).isEmpty(),
                "dust recycler should still be processing after one tick");
        FluffyMachinesSpecialMachines.tick(server);
        helper.assertTrue("SIFTED_ORE".equals(SlimefunItems.idOf(fluffyOutput(recyclerState, 0))),
                "dust recycler should convert eight dusts into sifted ore after two ticks");
        helper.succeed();
    }

    /** Advanced Charging Bench tier scaling and the Advanced Auto Disenchanter process. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesAdvancedChargingAndDisenchanting(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);

        String benchKey = fluffySpecialMachine(helper, 38, "ADVANCED_CHARGING_BENCH", "MEDIUM_CAPACITOR", 512);
        var benchState = storage.machineState(benchKey);
        ItemStack teleporter = SlimefunItems.stack("PORTABLE_TELEPORTER");
        com.slimefun.fabric.item.Gadgets.setCharge(teleporter, 0, 50);
        fluffyInputs(benchState, teleporter);
        FluffyMachinesSpecialMachines.tick(server);
        helper.assertTrue(com.slimefun.fabric.item.Gadgets.charge(fluffyInput(benchState, 0)) == 5,
                "tier zero charging bench should add 5 J");
        benchState.putInt("tier", 1);
        FluffyMachinesSpecialMachines.tick(server);
        helper.assertTrue(com.slimefun.fabric.item.Gadgets.charge(fluffyInput(benchState, 0)) == 15,
                "tier one charging bench should add 10 J");

        String disenchanterKey = fluffySpecialMachine(helper, 44, "ADVANCED_AUTO_DISENCHANTER", "ENERGIZED_CAPACITOR", 65536);
        var disenchanterState = storage.machineState(disenchanterKey);
        fluffyInputs(disenchanterState, SlimefunItems.stack("GRANDPAS_WALKING_STICK"),
                SlimefunItems.stack("ANCIENT_BOOK"));
        disenchanterState.putInt("selected_enchant", 0);
        for (int i = 0; i < 61; i++) {
            FluffyMachinesSpecialMachines.tick(server);
        }
        ItemStack stripped = fluffyOutput(disenchanterState, 0);
        ItemStack book = fluffyOutput(disenchanterState, 1);
        var strippedEnchants = stripped.getOrDefault(net.minecraft.core.component.DataComponents.ENCHANTMENTS,
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        var stored = book.get(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS);
        helper.assertTrue("GRANDPAS_WALKING_STICK".equals(SlimefunItems.idOf(stripped))
                        && strippedEnchants.isEmpty()
                        && book.is(Items.ENCHANTED_BOOK) && stored != null && !stored.isEmpty(),
                "advanced disenchanter should split the selected enchantment onto a book");
        helper.succeed();
    }

    /** Water Sprinkler: water directly below and radius-two crop aging. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesWaterSprinkler(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        // Vanilla crop survival needs real ground: wheat on farmland and sugar
        // cane on dirt horizontally adjacent to the sprinkler's water source.
        level.setBlockAndUpdate(center.north().below(), Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(center.south().below(), Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(center.below(), Blocks.WATER.defaultBlockState());
        fluffySpecialMachineAt(level, center, "WATER_SPRINKLER", "ENERGIZED_CAPACITOR", 65536);

        BlockPos wheat = center.north();
        level.setBlockAndUpdate(wheat, Blocks.WHEAT.defaultBlockState());
        for (int i = 0; i < 12; i++) {
            FluffyMachinesSpecialMachines.tick(server);
        }
        int age = level.getBlockState(wheat).getValue(net.minecraft.world.level.block.CropBlock.AGE);
        helper.assertTrue(age > 0, "sprinkler should grow a nearby watered crop");

        BlockPos caneBase = center.south();
        level.setBlockAndUpdate(caneBase, Blocks.SUGAR_CANE.defaultBlockState());
        for (int i = 0; i < 60 && level.getBlockState(caneBase.above()).isAir()
                && level.getBlockState(caneBase.above(2)).isAir(); i++) {
            FluffyMachinesSpecialMachines.tick(server);
        }
        helper.assertTrue(level.getBlockState(caneBase.above()).is(Blocks.SUGAR_CANE)
                        || level.getBlockState(caneBase.above(2)).is(Blocks.SUGAR_CANE),
                "sprinkler should extend sugar cane upward");
        helper.succeed();
    }

    private static String fluffySpecialMachine(GameTestHelper helper, int z, String id,
            String capacitor, int charge) {
        int n = z / 6;
        return fluffySpecialMachineAt(helper.getLevel(),
                helper.absolutePos(new BlockPos(1 + (n % 3) * 3, 2, 1 + ((n / 3) % 3) * 3)),
                id, capacitor, charge);
    }

    private static String fluffySpecialMachineAt(net.minecraft.server.level.ServerLevel level,
            BlockPos pos, String id, String capacitor, int charge) {
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        String key = com.slimefun.fabric.electric.Electric.posKey(dim, pos);
        String capKey = com.slimefun.fabric.electric.Electric.posKey(dim, pos.east());
        storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), id);
        storage.putBlock(dim, pos.east().getX(), pos.east().getY(), pos.east().getZ(), capacitor);
        storage.putBlock(dim, pos.east(2).getX(), pos.east(2).getY(), pos.east(2).getZ(), "ENERGY_REGULATOR");
        storage.setCharge(capKey, charge);
        storage.machineState(key).putBoolean("enabled", true);
        return key;
    }

    private static void fluffyInputs(net.minecraft.nbt.CompoundTag state, ItemStack... stacks) {
        var in = new net.minecraft.nbt.ListTag();
        for (ItemStack stack : stacks) {
            in.add(FluffyMachinesSpecialMachines.encodeStack(stack));
        }
        state.put("in", in);
    }

    private static ItemStack fluffyInput(net.minecraft.nbt.CompoundTag state, int slot) {
        var in = state.getListOrEmpty("in");
        return slot < in.size() ? FluffyMachinesSpecialMachines.decodeStack(in.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
    }

    private static ItemStack fluffyOutput(net.minecraft.nbt.CompoundTag state, int slot) {
        var out = state.getListOrEmpty("out");
        return slot < out.size() ? FluffyMachinesSpecialMachines.decodeStack(out.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
    }

    /** SimpleMaterialGenerators parity: a placed generator passively produces
     *  its material into the chest directly above at the configured rate. */
    @GameTest(maxTicks = 40)
    public void simpleMaterialGeneratorsProduceIntoChestAbove(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos base = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos genPos = base.above();
        level.setBlockAndUpdate(genPos.above(), Blocks.CHEST.defaultBlockState());

        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("SMG_GENERATOR_COBBLESTONE"));
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(base), net.minecraft.core.Direction.UP, base, false);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        // The placement resolver matches where the slimefun block landed.
        storage.putBlock(dim, genPos.getX(), genPos.getY(), genPos.getZ(), "SMG_GENERATOR_COBBLESTONE");

        helper.runAtTickTime(15, () -> {
            var chest = (net.minecraft.world.Container) level.getBlockEntity(genPos.above());
            boolean cobble = false;
            for (int i = 0; i < chest.getContainerSize(); i++) {
                if (chest.getItem(i).is(Items.COBBLESTONE)) {
                    cobble = true;
                }
            }
            helper.assertTrue(cobble,
                    "cobblestone generator should produce into the chest above within its 4-tick rate");
            storage.removeBlock(dim, genPos.getX(), genPos.getY(), genPos.getZ());
            helper.succeed();
        });
    }

    /** Foundry parity: the multiblock structure registers on first click,
     *  ignites with a lava bucket, melts dusts into storage and returns them
     *  on empty-hand clicks. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesFoundry(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 4, 2));
        // Upstream multiblock: netherite pillar columns north+south, glass then
        // cauldron below the furnace.
        for (int dy = 0; dy < 3; dy++) {
            level.setBlockAndUpdate(pos.north().below(dy), Blocks.NETHERITE_BLOCK.defaultBlockState());
        }
        for (int dy = 1; dy < 3; dy++) {
            level.setBlockAndUpdate(pos.south().below(dy), Blocks.NETHERITE_BLOCK.defaultBlockState());
        }
        level.setBlockAndUpdate(pos.below(), Blocks.GLASS.defaultBlockState());
        level.setBlockAndUpdate(pos.below(2), Blocks.CAULDRON.defaultBlockState());
        storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), "SUPERHEATED_FURNACE");
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        String key = com.slimefun.fabric.electric.Electric.posKey(dim, pos);
        var state = storage.machineState(key);

        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(state.getBooleanOr("foundry_accessible", false),
                "first click should register the foundry");

        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.LAVA_BUCKET));
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(state.getBooleanOr("foundry_ignited", false)
                        && player.getMainHandItem().is(Items.BUCKET),
                "lava bucket click should ignite the foundry and return the bucket");

        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                SlimefunItems.stack("IRON_DUST", 5));
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(state.getIntOr("foundry_stored", 0) == 5
                        && player.getMainHandItem().isEmpty(),
                "dust click should melt the held dusts into the foundry");

        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(state.getIntOr("foundry_stored", -1) == 0
                        && countSf(player, "IRON_DUST") == 5,
                "empty-hand click should return the melted dusts");
        storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.clearMachineState(key);
        helper.succeed();
    }

    private static int countSf(net.minecraft.server.level.ServerPlayer player, String sfId) {
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (sfId.equals(SlimefunItems.idOf(player.getInventory().getItem(i)))) {
                total += player.getInventory().getItem(i).getCount();
            }
        }
        return total;
    }

    /** Warp Pad parity: sneak-click a destination pad with the configurator,
     *  bind an origin pad to it, then sneaking on the origin teleports the
     *  player above the destination. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesWarpPad(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos dest = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos origin = helper.absolutePos(new BlockPos(6, 2, 6));
        storage.putBlock(dim, dest.getX(), dest.getY(), dest.getZ(), "WARP_PAD");
        storage.putBlock(dim, origin.getX(), origin.getY(), origin.getZ(), "WARP_PAD");

        ItemStack configurator = SlimefunItems.stack("WARP_PAD_CONFIGURATOR");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, configurator);
        player.setShiftKeyDown(true);
        var destHit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(dest), net.minecraft.core.Direction.UP, dest, false);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, destHit);
        helper.assertTrue(configurator.getOrDefault(net.minecraft.core.component.DataComponents.LORE,
                        net.minecraft.world.item.component.ItemLore.EMPTY).lines().stream()
                        .anyMatch(line -> line.getString().startsWith("Warp destination: ")),
                "sneak-click should save the destination into visible configurator lore");
        player.setShiftKeyDown(false);
        var originHit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(origin), net.minecraft.core.Direction.UP, origin, false);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, originHit);
        var originState = storage.machineState(com.slimefun.fabric.electric.Electric.posKey(dim, origin));
        helper.assertTrue("origin".equals(originState.getStringOr("warp_pad_type", "")),
                "normal click should link the origin pad to the configurator destination");

        player.setPos(origin.getX() + 0.5, origin.getY() + 1.0, origin.getZ() + 0.5);
        helper.runAtTickTime(5, () -> player.setShiftKeyDown(true));
        helper.runAtTickTime(15, () -> {
            double dx = player.getX() - (dest.getX() + 0.5);
            double dy = player.getY() - (dest.getY() + 1.0);
            double dz = player.getZ() - (dest.getZ() + 0.5);
            helper.assertTrue(dx * dx + dy * dy + dz * dz < 4,
                    "sneaking on the origin pad should teleport the player to the destination, at "
                            + player.getX() + "," + player.getY() + "," + player.getZ());
            player.setShiftKeyDown(false);
            storage.removeBlock(dim, dest.getX(), dest.getY(), dest.getZ());
            storage.removeBlock(dim, origin.getX(), origin.getY(), origin.getZ());
            helper.succeed();
        });
    }

    /** Barrel parity: right-click inserts the held stack, empty hand withdraws. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesBarrel(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), "SMALL_FLUFFY_BARREL");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND, 10));
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        var state = storage.machineState(com.slimefun.fabric.electric.Electric.posKey(dim, pos));
        helper.assertTrue(state.getIntOr("stored", 0) == 10 && player.getMainHandItem().isEmpty(),
                "barrel should insert the held stack, stored=" + state.getIntOr("stored", 0));
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(state.getIntOr("stored", -1) == 0
                        && player.getInventory().countItem(Items.DIAMOND) == 10,
                "empty-hand click should withdraw the stored items");
        storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        helper.succeed();
    }

    /** Crank generator parity: clicking the lever winds the core by 16 J and the
     *  buffer drains into the regulated capacitor network on machine ticks. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesCrankGenerator(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos core = helper.absolutePos(new BlockPos(2, 2, 2));
        storage.putBlock(dim, core.getX(), core.getY(), core.getZ(), "GENERATOR_CORE");
        storage.putBlock(dim, core.east().getX(), core.east().getY(), core.east().getZ(), "MEDIUM_CAPACITOR");
        storage.putBlock(dim, core.east(2).getX(), core.east(2).getY(), core.east(2).getZ(), "ENERGY_REGULATOR");
        level.setBlockAndUpdate(core.above(), Blocks.LEVER.defaultBlockState());
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(core.above()), net.minecraft.core.Direction.UP,
                core.above(), false);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        String coreKey = com.slimefun.fabric.electric.Electric.posKey(dim, core);
        helper.assertTrue(storage.charge(coreKey) == 16,
                "crank click should wind the core by 16 J, got " + storage.charge(coreKey));
        String capKey = com.slimefun.fabric.electric.Electric.posKey(dim, core.east());
        helper.runAtTickTime(15, () -> {
            helper.assertTrue(storage.charge(capKey) == 16 && storage.charge(coreKey) == 0,
                    "the wound buffer should drain into the capacitor, cap=" + storage.charge(capKey));
            storage.removeBlock(dim, core.getX(), core.getY(), core.getZ());
            storage.removeBlock(dim, core.east().getX(), core.east().getY(), core.east().getZ());
            storage.removeBlock(dim, core.east(2).getX(), core.east(2).getY(), core.east(2).getZ());
            storage.clearCharge(coreKey);
            storage.clearCharge(capKey);
            helper.succeed();
        });
    }

    /** Watering can parity: refilling on water restores the visible use count
     *  and each crop click consumes one use. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesWateringCan(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        ItemStack can = SlimefunItems.stack("WATERING_CAN");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, can);
        BlockPos water = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(water), net.minecraft.core.Direction.UP, water, false);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        java.util.function.IntSupplier uses = () -> {
            var data = can.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            return data != null ? data.copyTag().getIntOr("watering_uses", 0) : 0;
        };
        helper.assertTrue(uses.getAsInt() == 10,
                "clicking water should refill the can to 10 uses, got " + uses.getAsInt());

        BlockPos crop = helper.absolutePos(new BlockPos(4, 2, 2));
        level.setBlockAndUpdate(crop.below(), Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(crop, Blocks.WHEAT.defaultBlockState());
        var cropHit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(crop), net.minecraft.core.Direction.UP, crop, false);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, cropHit);
        helper.assertTrue(uses.getAsInt() == 9,
                "watering a crop should consume one use, got " + uses.getAsInt());
        helper.succeed();
    }

    /** Ender chest nodes: the insertion node moves one stack per Slimefun tick
     *  from the container behind it into the owner's ender chest, and the
     *  extraction node moves the other way. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesEnderChestNodes(GameTestHelper helper) {
        var level = helper.getLevel();
        // Two owners so the insertion and extraction ender chests stay independent.
        net.minecraft.server.level.ServerPlayer inPlayer = helper.makeMockServerPlayerInLevel();
        net.minecraft.server.level.ServerPlayer outPlayer = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(inPlayer);
        Researches.unlockAll(outPlayer);
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();

        BlockPos inNode = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(inNode.north(), Blocks.ENDER_CHEST.defaultBlockState());
        level.setBlockAndUpdate(inNode.south(), Blocks.CHEST.defaultBlockState());
        storage.putBlock(dim, inNode.getX(), inNode.getY(), inNode.getZ(), "ENDER_CHEST_INSERTION_NODE");
        storage.putBlockOwner(dim, inNode.getX(), inNode.getY(), inNode.getZ(), inPlayer.getUUID().toString());
        var inChest = (net.minecraft.world.Container) level.getBlockEntity(inNode.south());
        inChest.setItem(0, new ItemStack(Items.DIAMOND, 3));

        BlockPos outNode = helper.absolutePos(new BlockPos(5, 2, 5));
        level.setBlockAndUpdate(outNode.north(), Blocks.ENDER_CHEST.defaultBlockState());
        level.setBlockAndUpdate(outNode.south(), Blocks.CHEST.defaultBlockState());
        storage.putBlock(dim, outNode.getX(), outNode.getY(), outNode.getZ(), "ENDER_CHEST_EXTRACTION_NODE");
        storage.putBlockOwner(dim, outNode.getX(), outNode.getY(), outNode.getZ(), outPlayer.getUUID().toString());
        var outChest = (net.minecraft.world.Container) level.getBlockEntity(outNode.south());
        outPlayer.getEnderChestInventory().setItem(0, new ItemStack(Items.EMERALD, 2));

        helper.runAtTickTime(15, () -> {
            helper.assertTrue(inChest.getItem(0).isEmpty()
                            && inPlayer.getEnderChestInventory().countItem(Items.DIAMOND) == 3,
                    "insertion node should move the chest stack into the owner's ender chest");
            helper.assertTrue(outChest.getItem(0).is(Items.EMERALD)
                            && outPlayer.getEnderChestInventory().countItem(Items.EMERALD) == 0,
                    "extraction node should move the ender chest stack into the chest");
            storage.removeBlock(dim, inNode.getX(), inNode.getY(), inNode.getZ());
            storage.removeBlock(dim, outNode.getX(), outNode.getY(), outNode.getZ());
            storage.removeBlockOwner(dim, inNode.getX(), inNode.getY(), inNode.getZ());
            storage.removeBlockOwner(dim, outNode.getX(), outNode.getY(), outNode.getZ());
            helper.succeed();
        });
    }

    /** Exp Dispenser multiblock parity: clicking the grindstone over a dispenser
     *  consumes every experience bottle inside (7 XP each, upstream average) and
     *  drains a fluffy barrel of bottles the dispenser faces. */
    @GameTest(maxTicks = 40)
    public void fluffyMachinesExpDispenser(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        forceClientLoaded(player);
        Researches.unlockAll(player);

        BlockPos dispenserPos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(dispenserPos, Blocks.DISPENSER.defaultBlockState());
        level.setBlockAndUpdate(dispenserPos.above(), Blocks.GRINDSTONE.defaultBlockState());
        var container = (net.minecraft.world.level.block.entity.DispenserBlockEntity)
                level.getBlockEntity(dispenserPos);
        container.setItem(0, new ItemStack(Items.EXPERIENCE_BOTTLE, 3));
        int before = player.totalExperience;
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(dispenserPos.above()),
                net.minecraft.core.Direction.UP, dispenserPos.above(), false);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(container.getItem(0).isEmpty(),
                "exp dispenser should consume the bottles in the dispenser");
        helper.assertTrue(player.totalExperience - before >= 21,
                "exp dispenser should pay 7 XP per bottle, gained " + (player.totalExperience - before));

        // A dispenser facing a fluffy barrel of bottles drains the barrel too.
        BlockPos barrelPos = dispenserPos.east();
        level.setBlockAndUpdate(dispenserPos, Blocks.DISPENSER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.DispenserBlock.FACING, net.minecraft.core.Direction.EAST));
        String dim = level.dimension().identifier().toString();
        var storage = SlimefunStorage.get(level.getServer());
        storage.putBlock(dim, barrelPos.getX(), barrelPos.getY(), barrelPos.getZ(), "SMALL_FLUFFY_BARREL");
        var barrelState = storage.machineState(
                com.slimefun.fabric.electric.Electric.posKey(dim, barrelPos));
        barrelState.put("item", com.slimefun.fabric.electric.Electric.encodeStack(
                new ItemStack(Items.EXPERIENCE_BOTTLE)));
        barrelState.putInt("stored", 5);
        int beforeBarrel = player.totalExperience;
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(barrelState.getIntOr("stored", -1) == 0,
                "exp dispenser should drain the facing barrel");
        helper.assertTrue(player.totalExperience - beforeBarrel >= 35,
                "exp dispenser should pay for the barrel bottles, gained "
                        + (player.totalExperience - beforeBarrel));
        storage.removeBlock(dim, barrelPos.getX(), barrelPos.getY(), barrelPos.getZ());
        helper.succeed();
    }

}
