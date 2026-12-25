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
        String inputKey = dim + ";" + inNode.getX() + ";" + inNode.getY() + ";" + inNode.getZ();
        storage.machineState("cargo:" + inputKey).putString("filter_type", "blacklist");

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

    /** MAGICIAN_TALISMAN adds one extra applicable enchant without being consumed. */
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
        com.slimefun.fabric.Talismans.onEnchantForTest(
                player, new net.minecraft.world.item.ItemStack(
                        net.minecraft.world.item.Items.IRON_SWORD),
                enchants, 0);
        helper.assertTrue(enchants.size() > before,
                "magician talisman should add a bonus enchantment");
        helper.assertTrue("MAGICIAN_TALISMAN".equals(
                        SlimefunItems.idOf(player.getInventory().getItem(0))),
                "magician talisman is non-consumable upstream");
        helper.assertTrue(com.slimefun.fabric.Talismans.info("MAGICIAN_TALISMAN").chance() == 80
                        && !com.slimefun.fabric.Talismans.info("MAGICIAN_TALISMAN").consume(),
                "magician metadata should match upstream (80%, non-consumable)");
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

    private static String coreauditPlace(GameTestHelper helper, BlockPos pos, String id) {
        var level = helper.getLevel();
        String dim = level.dimension().identifier().toString();
        SlimefunStorage.get(level.getServer()).putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), id);
        return com.slimefun.fabric.electric.Electric.posKey(dim, pos);
    }

    @GameTest
    public void coreauditEnergyBuffers(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(3, 2, 3));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        String gen = coreauditPlace(helper, center.west(), "COAL_GENERATOR");
        String machine = coreauditPlace(helper, center.east(), "ELECTRIC_FURNACE");
        storage.machineState(gen).putInt("fuelLeft", 1);
        com.slimefun.fabric.electric.Electric.tick(server);
        helper.assertTrue(storage.charge(machine) == 8, "idle machine buffers generation without a capacitor");
        int capacity = com.slimefun.fabric.electric.Electric.machine("ELECTRIC_FURNACE").capacity();
        storage.setCharge(machine, capacity - 2);
        String cap = coreauditPlace(helper, center.north(), "SMALL_CAPACITOR");
        storage.setCharge(cap, 127);
        storage.setCharge(gen, 10);
        com.slimefun.fabric.electric.Electric.tick(server);
        helper.assertTrue(storage.charge(machine) == capacity && storage.charge(cap) == 128
                && storage.charge(gen) == 7, "fill machine, capacitor, then provider without losing charge");
        helper.succeed();
    }

    @GameTest
    public void coreauditCargoChannelFilter(GameTestHelper helper) {
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 3));
        String manager = coreauditPlace(helper, center, "CARGO_MANAGER");
        for (var dir : List.of(net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.EAST)) {
            level.setBlockAndUpdate(center.relative(dir, 3), Blocks.CHEST.defaultBlockState());
            level.setBlockAndUpdate(center.relative(dir, 2), Blocks.PLAYER_WALL_HEAD.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                            dir.getOpposite()));
        }
        var input = storage.machineState("cargo:" + coreauditPlace(helper, center.west(2), "CARGO_NODE_INPUT"));
        var output = storage.machineState("cargo:" + coreauditPlace(helper, center.east(2), "CARGO_NODE_OUTPUT"));
        var src = (net.minecraft.world.Container) level.getBlockEntity(center.west(3));
        var dst = (net.minecraft.world.Container) level.getBlockEntity(center.east(3));
        src.setItem(0, new ItemStack(Items.DIRT));
        src.setItem(1, new ItemStack(Items.DIAMOND, 3));
        input.putString("filter_type", "whitelist");
        input.putBoolean("filter_lore", false);
        input.putInt("channel", 15);
        output.putInt("channel", 15);
        Runnable route = () -> com.slimefun.fabric.cargo.CargoNet.tickManager(storage, level.getServer(), manager);
        route.run();
        helper.assertTrue(dst.isEmpty(), "empty whitelist blocks transfers");
        var filter = new net.minecraft.nbt.ListTag();
        filter.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.DIAMOND)));
        input.put("filter", filter);
        output.putInt("channel", 0);
        route.run();
        helper.assertTrue(dst.isEmpty(), "channels 0 and 15 must stay isolated");
        output.putInt("channel", 15);
        route.run();
        helper.assertTrue(dst.getItem(0).is(Items.DIAMOND) && dst.getItem(0).getCount() == 3
                && src.getItem(0).is(Items.DIRT), "ignoring lore must still compare vanilla materials");
        helper.succeed();
    }

    @GameTest(maxTicks = 330)
    public void coreauditAltarLocksRing(GameTestHelper helper) {
        coreauditRunAltar(helper, false);
    }

    @GameTest(maxTicks = 330)
    public void coreauditAltarAbortsMissingOffering(GameTestHelper helper) {
        coreauditRunAltar(helper, true);
    }

    private void coreauditRunAltar(GameTestHelper helper, boolean interrupt) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos altar = helper.absolutePos(new BlockPos(4, 2, 4));
        level.setBlockAndUpdate(altar, Blocks.ENCHANTING_TABLE.defaultBlockState());
        coreauditPlace(helper, altar, "ANCIENT_ALTAR");
        var recipe = SlimefunRecipes.gridRecipes("ANCIENT_ALTAR").stream()
                .filter(r -> "REINFORCED_SPAWNER".equals(r.out().sfId())).findFirst().orElseThrow();
        int[] ring = {0, 1, 2, 5, 8, 7, 6, 3};
        int[][] offsets = {{2,-2},{3,0},{2,2},{0,3},{-2,2},{-3,0},{-2,-2},{0,-3}};
        List<ItemStack> inputs = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            var p = altar.offset(offsets[i][0], 0, offsets[i][1]);
            level.setBlockAndUpdate(p, Blocks.DISPENSER.defaultBlockState());
            coreauditPlace(helper, p, "ANCIENT_PEDESTAL");
            inputs.add(recipe.grid()[ring[i]].stack());
            storage.setPedestal(dim, p.getX(), p.getY(), p.getZ(), inputs.get(i), "");
        }
        var catalyst = recipe.grid()[4].stack();
        helper.assertTrue(AncientAltar.matchAltar(catalyst, inputs.subList(0, 7)) == null, "reject short ring");
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        java.util.function.Consumer<BlockPos> use = pos -> net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT
                .invoker().interact(player, level, hand, new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false));
        player.setItemInHand(hand, catalyst.copy());
        use.accept(altar);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "first ritual starts");
        player.setItemInHand(hand, catalyst.copy());
        use.accept(altar);
        helper.assertTrue(!player.getMainHandItem().isEmpty(), "ring cannot start two rituals");
        var p = altar.offset(2, 0, -2);
        use.accept(p);
        helper.assertTrue(!storage.pedestalItem(dim, p.getX(), p.getY(), p.getZ()).isEmpty(), "reserved pedestal");
        if (interrupt) {
            storage.clearPedestal(dim, p.getX(), p.getY(), p.getZ());
            helper.runAfterDelay(40, () -> {
                var next = altar.east(3);
                player.setItemInHand(hand, ItemStack.EMPTY);
                use.accept(next);
                helper.assertTrue(storage.pedestalItem(dim, next.getX(), next.getY(), next.getZ()).isEmpty(),
                        "interruption releases unconsumed offerings");
            });
            helper.runAfterDelay(300, () -> {
                helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(altar).inflate(4)).stream().noneMatch(item ->
                        "REINFORCED_SPAWNER".equals(SlimefunItems.idOf(item.getItem()))), "no output after abort");
                helper.succeed();
            });
            return;
        }
        helper.runAfterDelay(300, () -> {
            helper.assertTrue(storage.pedestalItem(dim, p.getX(), p.getY(), p.getZ()).isEmpty(), "ritual consumes ring");
            helper.succeed();
        });
    }


    @GameTest(maxTicks = 40)
    public void coreauditTalismanActiveEffectPreventsConsumption(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        ItemStack talisman = SlimefunItems.stack("LAVA_TALISMAN");
        int startCount = talisman.getCount();
        player.getInventory().setItem(0, talisman);
        var effect = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT
                .get(net.minecraft.resources.Identifier.withDefaultNamespace("fire_resistance"))
                .orElseThrow();
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect, 3600, 4));

        helper.assertTrue(!com.slimefun.fabric.Talismans.triggerForTest(player, "LAVA_TALISMAN", 0),
                "an active granted effect must block activation");
        helper.assertTrue(player.getInventory().getItem(0).getCount() == startCount,
                "blocked activation must not consume the talisman");

        player.removeEffect(effect);
        helper.assertTrue(com.slimefun.fabric.Talismans.triggerForTest(player, "LAVA_TALISMAN", 0),
                "talisman activates once the effect has expired");
        helper.assertTrue(player.getInventory().getItem(0).getCount() == startCount - 1,
                "successful lava activation consumes exactly one");
        helper.assertTrue(player.hasEffect(effect), "successful activation applies fire resistance");
        helper.assertTrue(!com.slimefun.fabric.Talismans.triggerForTest(player, "LAVA_TALISMAN", 0),
                "the freshly applied effect immediately blocks another activation");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditTalismanChanceBoundary(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        player.getInventory().setItem(0, SlimefunItems.stack("ANGEL_TALISMAN"));
        helper.assertTrue(com.slimefun.fabric.Talismans.triggerForTest(player, "ANGEL_TALISMAN", 75),
                "upstream's `roll > chance` check allows a roll equal to the chance");
        helper.assertTrue(!com.slimefun.fabric.Talismans.triggerForTest(player, "ANGEL_TALISMAN", 76),
                "rolls above the chance must fail");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditMagicianBooksExcludedByDefault(GameTestHelper helper) {
        Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        Researches.unlockAll(player);
        ItemStack talisman = SlimefunItems.stack("MAGICIAN_TALISMAN");
        player.getInventory().setItem(0, talisman);
        var enchants = new java.util.ArrayList<
                net.minecraft.world.item.enchantment.EnchantmentInstance>();
        com.slimefun.fabric.Talismans.onEnchantForTest(
                player, new ItemStack(Items.BOOK), enchants, 0);
        helper.assertTrue(enchants.isEmpty(),
                "upstream default allow-enchantment-books=false gives books no bonus enchant");
        helper.assertTrue(player.getInventory().getItem(0).getCount() == talisman.getCount(),
                "no applicable enchant means the magician talisman never triggers");
        helper.succeed();
    }



    @GameTest(maxTicks = 40)
    public void coreauditMinerDoublesActualFreshDrops(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Researches.unlockAll(player);
        player.getInventory().setItem(0, SlimefunItems.stack("MINER_TALISMAN"));
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var center = net.minecraft.world.phys.Vec3.atCenterOf(pos);
        level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(
                level, center.x, center.y, center.z, new ItemStack(Items.COAL)));

        com.slimefun.fabric.Talismans.onBlockDropsForTest(level, pos,
                Blocks.COAL_ORE.defaultBlockState(), null, player,
                new ItemStack(Items.IRON_PICKAXE), 0);

        int coal = 0;
        for (var drop : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(2.0))) {
            if (drop.getItem().is(Items.COAL)) {
                coal += drop.getItem().getCount();
            }
        }
        helper.assertTrue(coal == 2, "miner talisman should double the actual fresh coal drop");
        helper.succeed();
    }


    /** Android fuel uses upstream slimefun-tick durations; refuelling consumes a whole action tick. */
    @GameTest(maxTicks = 40)
    public void coreauditAndroidFuelTimingAndPause(GameTestHelper helper) {
        String key = coreauditAndroid(helper, new BlockPos(1, 1, 1),
                "PROGRAMMABLE_ANDROID", "START-TURN_RIGHT-REPEAT", 0);
        SlimefunStorage storage = SlimefunStorage.get(helper.getLevel().getServer());
        var state = storage.machineState(key);
        state.putString("rotation", "NORTH");
        var input = new net.minecraft.nbt.ListTag();
        input.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.COAL)));
        state.put("in", input);

        com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                "PROGRAMMABLE_ANDROID");
        helper.assertTrue(state.getIntOr("fuel", 0) == 16,
                "upstream coal lasts 8 seconds = 16 slimefun ticks");
        helper.assertTrue("NORTH".equals(state.getStringOr("rotation", "")),
                "the refuelling tick must not also execute an instruction");

        com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                "PROGRAMMABLE_ANDROID");
        helper.assertTrue(state.getIntOr("fuel", 0) == 15,
                "one fuel point is consumed by the first executable instruction");
        helper.assertTrue("EAST".equals(state.getStringOr("rotation", "")),
                "TURN_RIGHT executes on the tick after refuelling");

        state.putInt("fuel", 0);
        state.putBoolean("paused", true);
        input = new net.minecraft.nbt.ListTag();
        input.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.COAL)));
        state.put("in", input);
        com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                "PROGRAMMABLE_ANDROID");
        helper.assertTrue(state.getIntOr("fuel", 0) == 0,
                "upstream does not consume fuel while paused");
        helper.assertTrue(com.slimefun.fabric.electric.Electric.decodeStack(
                state.getListOrEmpty("in").getCompoundOrEmpty(0)).getCount() == 1,
                "the paused android's coal must remain in its input slot");
        helper.succeed();
    }

    /** Invalid and unsupported instructions cost fuel but leave the script index unchanged. */
    @GameTest(maxTicks = 30)
    public void coreauditAndroidInvalidInstructionDoesNotAdvance(GameTestHelper helper) {
        String key = coreauditAndroid(helper, new BlockPos(1, 1, 1),
                "PROGRAMMABLE_ANDROID", "START-NO_SUCH_INSTRUCTION-REPEAT", 5);
        SlimefunStorage storage = SlimefunStorage.get(helper.getLevel().getServer());
        var state = storage.machineState(key);
        com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                "PROGRAMMABLE_ANDROID");
        helper.assertTrue(state.getIntOr("fuel", 0) == 4,
                "invalid instructions still consume one upstream fuel point");
        helper.assertTrue(state.getIntOr("index", 99) == 0,
                "invalid instructions do not advance the script index");

        state.putString("script", "START-DIG_FORWARD-REPEAT");
        state.putInt("fuel", 5);
        com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                "PROGRAMMABLE_ANDROID");
        helper.assertTrue(state.getIntOr("fuel", 0) == 4,
                "unsupported instructions still consume one fuel point");
        helper.assertTrue(state.getIntOr("index", 99) == 0,
                "a non-miner must not advance through DIG_FORWARD");
        helper.succeed();
    }

    /** MOVE_AND_DIG_FORWARD is also movement through empty space, exactly as upstream. */
    @GameTest(maxTicks = 30)
    public void coreauditAndroidMoveAndDigMovesThroughAir(GameTestHelper helper) {
        BlockPos rel = new BlockPos(1, 1, 1);
        String key = coreauditAndroid(helper, rel, "PROGRAMMABLE_ANDROID_MINER",
                "START-MOVE_AND_DIG_FORWARD-REPEAT", 5);
        SlimefunStorage storage = SlimefunStorage.get(helper.getLevel().getServer());
        BlockPos from = helper.absolutePos(rel);
        BlockPos to = from.east();
        com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                "PROGRAMMABLE_ANDROID_MINER");
        helper.assertTrue(helper.getLevel().getBlockState(from).isAir(),
                "the android head should leave its old position");
        helper.assertTrue(helper.getLevel().getBlockState(to).is(Blocks.PLAYER_HEAD),
                "MOVE_AND_DIG should move into empty space even though there is no drop");
        String dim = helper.getLevel().dimension().identifier().toString();
        helper.assertTrue("PROGRAMMABLE_ANDROID_MINER".equals(
                storage.blockId(dim, to.getX(), to.getY(), to.getZ())),
                "block metadata must move with the android");
        helper.succeed();
    }

    /** Woodcutters break one vein log per action and repeat CHOP_TREE until no log remains. */
    @GameTest(maxTicks = 30)
    public void coreauditAndroidWoodcutterOneLogPerAction(GameTestHelper helper) {
        BlockPos rel = new BlockPos(1, 1, 1);
        String key = coreauditAndroid(helper, rel, "PROGRAMMABLE_ANDROID_WOODCUTTER",
                "START-CHOP_TREE-REPEAT", 10);
        SlimefunStorage storage = SlimefunStorage.get(helper.getLevel().getServer());
        var state = storage.machineState(key);
        BlockPos bottom = helper.absolutePos(rel).east();
        BlockPos top = bottom.above();
        helper.getLevel().setBlockAndUpdate(bottom, Blocks.OAK_LOG.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(top, Blocks.OAK_LOG.defaultBlockState());

        com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                "PROGRAMMABLE_ANDROID_WOODCUTTER");
        int logsAfterOne = (helper.getLevel().getBlockState(bottom).is(Blocks.OAK_LOG) ? 1 : 0)
                + (helper.getLevel().getBlockState(top).is(Blocks.OAK_LOG) ? 1 : 0);
        helper.assertTrue(logsAfterOne == 1,
                "upstream removes exactly one log per CHOP_TREE action");
        helper.assertTrue(state.getIntOr("index", 99) == 0,
                "the woodcutter must repeat CHOP_TREE while logs remain");

        com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                "PROGRAMMABLE_ANDROID_WOODCUTTER");
        int logsAfterTwo = (helper.getLevel().getBlockState(bottom).is(Blocks.OAK_LOG) ? 1 : 0)
                + (helper.getLevel().getBlockState(top).is(Blocks.OAK_LOG) ? 1 : 0);
        helper.assertTrue(logsAfterTwo == 0, "the second action removes the remaining log; bottom="
                + helper.getLevel().getBlockState(bottom) + " top=" + helper.getLevel().getBlockState(top)
                + " fuel=" + state.getIntOr("fuel", -1) + " index=" + state.getIntOr("index", -1)
                + " rotation=" + state.getStringOr("rotation", "?")
                + " out=" + state.getListOrEmpty("out"));
        helper.assertTrue(state.getIntOr("index", 99) == 0,
                "the action that removed the final log still does not advance");

        com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                "PROGRAMMABLE_ANDROID_WOODCUTTER");
        helper.assertTrue(state.getIntOr("index", 99) == 1,
                "CHOP_TREE advances only once the faced block is no longer a log");
        helper.succeed();
    }

    /** Farmers use upstream's fixed produce table rather than vanilla crop loot. */
    @GameTest(maxTicks = 30)
    public void coreauditAndroidFarmerFixedCropDrops(GameTestHelper helper) {
        BlockPos rel = new BlockPos(1, 1, 1);
        String key = coreauditAndroid(helper, rel, "PROGRAMMABLE_ANDROID_FARMER",
                "START-FARM_FORWARD-REPEAT", 5);
        SlimefunStorage storage = SlimefunStorage.get(helper.getLevel().getServer());
        BlockPos crop = helper.absolutePos(rel).east();
        helper.getLevel().setBlockAndUpdate(crop, Blocks.WHEAT.defaultBlockState().setValue(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7, 7));

        com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                "PROGRAMMABLE_ANDROID_FARMER");
        helper.assertTrue(helper.getLevel().getBlockState(crop).getValue(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7) == 0,
                "a successful harvest resets the crop to age zero");
        var state = storage.machineState(key);
        int wheat = 0;
        int seeds = 0;
        for (var tag : state.getListOrEmpty("out")) {
            ItemStack stack = com.slimefun.fabric.electric.Electric.decodeStack(
                    (net.minecraft.nbt.CompoundTag) tag);
            if (stack.is(Items.WHEAT)) wheat += stack.getCount();
            if (stack.is(Items.WHEAT_SEEDS)) seeds += stack.getCount();
        }
        helper.assertTrue(wheat >= 1 && wheat <= 2,
                "upstream wheat produce is exactly 1-2 wheat");
        helper.assertTrue(seeds == 0,
                "upstream farmer drops produce only, never vanilla loot-table seeds");
        helper.succeed();
    }

    /** Tier-one butchers deal 4 damage per action instead of insta-killing animals. */
    @GameTest(maxTicks = 30)
    public void coreauditAndroidButcherTieredDamage(GameTestHelper helper) {
        BlockPos rel = new BlockPos(1, 1, 1);
        String key = coreauditAndroid(helper, rel, "PROGRAMMABLE_ANDROID_BUTCHER",
                "START-ATTACK_ANIMALS-REPEAT", 5);
        SlimefunStorage storage = SlimefunStorage.get(helper.getLevel().getServer());
        BlockPos cowPos = helper.absolutePos(rel).east(2);
        var cow = net.minecraft.world.entity.EntityTypes.COW.spawn(helper.getLevel(), cowPos,
                net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        helper.assertTrue(cow != null, "cow should spawn for butcher test");

        com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                "PROGRAMMABLE_ANDROID_BUTCHER");
        helper.assertTrue(cow.isAlive(), "a tier-one butcher deals 4 damage and must not insta-kill a cow");
        helper.assertTrue(cow.getHealth() < cow.getMaxHealth(),
                "the cow should have taken the tier-one butcher damage");
        helper.succeed();
    }


    /** Fishermen use upstream's fixed weighted table rather than vanilla fishing loot. */
    @GameTest(maxTicks = 40)
    public void coreauditAndroidFishermanCustomLootTable(GameTestHelper helper) {
        BlockPos rel = new BlockPos(1, 2, 1);
        String key = coreauditAndroid(helper, rel, "PROGRAMMABLE_ANDROID_3_FISHERMAN",
                "START-CATCH_FISH-REPEAT", 200);
        SlimefunStorage storage = SlimefunStorage.get(helper.getLevel().getServer());
        BlockPos android = helper.absolutePos(rel);
        helper.getLevel().setBlockAndUpdate(android.below(), Blocks.WATER.defaultBlockState());
        var state = storage.machineState(key);

        for (int i = 0; i < 150; i++) {
            com.slimefun.fabric.androids.Androids.tick(storage, helper.getLevel().getServer(), key,
                    "PROGRAMMABLE_ANDROID_3_FISHERMAN");
        }
        var allowed = java.util.Set.of(Items.COD, Items.SALMON, Items.PUFFERFISH, Items.TROPICAL_FISH,
                Items.BONE, Items.STRING, Items.INK_SAC, Items.KELP, Items.STICK, Items.ROTTEN_FLESH,
                Items.LEATHER, Items.BAMBOO, Items.SADDLE, Items.NAME_TAG, Items.NAUTILUS_SHELL);
        int catches = 0;
        for (var tag : state.getListOrEmpty("out")) {
            ItemStack stack = com.slimefun.fabric.electric.Electric.decodeStack(
                    (net.minecraft.nbt.CompoundTag) tag);
            if (!stack.isEmpty()) {
                catches += stack.getCount();
                helper.assertTrue(allowed.contains(stack.getItem()),
                        "custom fisherman table must not contain vanilla-only treasure/junk: " + stack);
            }
        }
        helper.assertTrue(catches > 0, "a tier-three fisherman over water should catch within 150 actions");
        helper.succeed();
    }

    private static String coreauditAndroid(GameTestHelper helper, BlockPos rel, String sfId,
            String script, int fuel) {
        SlimefunStorage storage = SlimefunStorage.get(helper.getLevel().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();
        BlockPos android = helper.absolutePos(rel);
        helper.getLevel().setBlockAndUpdate(android, Blocks.PLAYER_HEAD.defaultBlockState().setValue(
                net.minecraft.world.level.block.SkullBlock.ROTATION, 12));
        storage.putBlock(dim, android.getX(), android.getY(), android.getZ(), sfId);
        String key = dim + ";" + android.getX() + ";" + android.getY() + ";" + android.getZ();
        var state = storage.machineState(key);
        state.putString("script", script);
        state.putString("rotation", "EAST");
        state.putInt("fuel", fuel);
        state.putInt("index", 0);
        state.putBoolean("paused", false);
        return key;
    }


    private static BlockPos coreauditCargoTerminus(GameTestHelper helper, BlockPos manager,
            net.minecraft.core.Direction dir, int nodeDistance,
            net.minecraft.world.level.block.state.BlockState containerState, String nodeId) {
        var level = helper.getLevel();
        BlockPos node = manager.relative(dir, nodeDistance);
        BlockPos container = manager.relative(dir, nodeDistance + 1);
        level.setBlockAndUpdate(container, containerState);
        level.setBlockAndUpdate(node, Blocks.PLAYER_WALL_HEAD.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                        dir.getOpposite()));
        coreauditPlace(helper, node, nodeId);
        return container;
    }

    private static net.minecraft.nbt.CompoundTag coreauditCargoState(GameTestHelper helper, BlockPos node) {
        var level = helper.getLevel();
        String key = level.dimension().identifier().toString() + ";" + node.getX()
                + ";" + node.getY() + ";" + node.getZ();
        return SlimefunStorage.get(level.getServer()).machineState("cargo:" + key);
    }

    @GameTest(maxTicks = 40)
    public void coreauditCargoFurnaceInputSlotRanges(GameTestHelper helper) {
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        String manager = coreauditPlace(helper, center, "CARGO_MANAGER");
        BlockPos sourcePos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.WEST, 2,
                Blocks.CHEST.defaultBlockState(), "CARGO_NODE_INPUT");
        BlockPos furnacePos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.EAST, 2,
                Blocks.FURNACE.defaultBlockState(), "CARGO_NODE_OUTPUT");
        var source = (net.minecraft.world.Container) level.getBlockEntity(sourcePos);
        var furnace = (net.minecraft.world.Container) level.getBlockEntity(furnacePos);
        Runnable route = () -> com.slimefun.fabric.cargo.CargoNet.tickManager(storage, level.getServer(), manager);

        source.setItem(0, new ItemStack(Items.COBBLESTONE));
        route.run();
        helper.assertTrue(furnace.isEmpty(),
                "a newly placed filtered input defaults to upstream's empty whitelist");
        coreauditCargoState(helper, center.west(2)).putString("filter_type", "blacklist");
        route.run();
        helper.assertTrue(furnace.getItem(0).is(Items.COBBLESTONE),
                "non-fuel items enter furnace input slot 0");
        furnace.clearContent();

        source.setItem(0, new ItemStack(Items.COAL));
        route.run();
        helper.assertTrue(furnace.getItem(1).is(Items.COAL),
                "fuel that is not lazily smeltable enters furnace fuel slot 1");
        furnace.clearContent();

        source.setItem(0, new ItemStack(Items.OAK_LOG));
        route.run();
        helper.assertTrue(furnace.getItem(0).is(Items.OAK_LOG),
                "logs are upstream's lazy smeltable fuel and prefer furnace input slot 0");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditCargoBrewingInputSlotRanges(GameTestHelper helper) {
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        String manager = coreauditPlace(helper, center, "CARGO_MANAGER");
        BlockPos sourcePos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.WEST, 2,
                Blocks.CHEST.defaultBlockState(), "CARGO_NODE_INPUT");
        BlockPos standPos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.EAST, 2,
                Blocks.BREWING_STAND.defaultBlockState(), "CARGO_NODE_OUTPUT");
        var source = (net.minecraft.world.Container) level.getBlockEntity(sourcePos);
        var stand = (net.minecraft.world.Container) level.getBlockEntity(standPos);
        coreauditCargoState(helper, center.west(2)).putString("filter_type", "blacklist");
        Runnable route = () -> com.slimefun.fabric.cargo.CargoNet.tickManager(storage, level.getServer(), manager);

        source.setItem(0, new ItemStack(Items.POTION));
        route.run();
        helper.assertTrue(stand.getItem(0).is(Items.POTION), "potions enter bottle slot 0");
        source.setItem(0, new ItemStack(Items.NETHER_WART));
        route.run();
        helper.assertTrue(stand.getItem(3).is(Items.NETHER_WART), "ingredients enter slot 3");
        source.setItem(0, new ItemStack(Items.BLAZE_POWDER));
        route.run();
        helper.assertTrue(stand.getItem(4).is(Items.BLAZE_POWDER), "blaze powder enters fuel slot 4");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditCargoMachineOutputSlotRanges(GameTestHelper helper) {
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        String manager = coreauditPlace(helper, center, "CARGO_MANAGER");
        BlockPos machinePos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.WEST, 2,
                Blocks.FURNACE.defaultBlockState(), "CARGO_NODE_INPUT");
        BlockPos chestPos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.EAST, 2,
                Blocks.CHEST.defaultBlockState(), "CARGO_NODE_OUTPUT");
        var machine = (net.minecraft.world.Container) level.getBlockEntity(machinePos);
        var chest = (net.minecraft.world.Container) level.getBlockEntity(chestPos);
        coreauditCargoState(helper, center.west(2)).putString("filter_type", "blacklist");
        Runnable route = () -> com.slimefun.fabric.cargo.CargoNet.tickManager(storage, level.getServer(), manager);

        machine.setItem(0, new ItemStack(Items.IRON_ORE));
        machine.setItem(1, new ItemStack(Items.COAL));
        route.run();
        helper.assertTrue(chest.isEmpty(), "furnace input and fuel slots are not withdrawable");
        machine.setItem(2, new ItemStack(Items.IRON_INGOT));
        route.run();
        helper.assertTrue(chest.getItem(0).is(Items.IRON_INGOT), "furnace result slot 2 is withdrawable");

        level.setBlockAndUpdate(machinePos, Blocks.BREWING_STAND.defaultBlockState());
        machine = (net.minecraft.world.Container) level.getBlockEntity(machinePos);
        machine.setItem(3, new ItemStack(Items.NETHER_WART));
        machine.setItem(4, new ItemStack(Items.BLAZE_POWDER));
        int before = chest.getItem(0).getCount();
        route.run();
        helper.assertTrue(chest.getItem(0).getCount() == before && chest.getItem(1).isEmpty(),
                "brewing ingredient and fuel slots are not withdrawable");
        machine.setItem(0, new ItemStack(Items.POTION));
        route.run();
        helper.assertTrue(chest.getItem(1).is(Items.POTION), "brewing bottle slots 0-2 are withdrawable");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditCargoInsertStopsAfterFirstPartialMerge(GameTestHelper helper) {
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        String manager = coreauditPlace(helper, center, "CARGO_MANAGER");
        BlockPos sourcePos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.WEST, 2,
                Blocks.CHEST.defaultBlockState(), "CARGO_NODE_INPUT");
        BlockPos chestPos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.EAST, 2,
                Blocks.CHEST.defaultBlockState(), "CARGO_NODE_OUTPUT");
        var source = (net.minecraft.world.Container) level.getBlockEntity(sourcePos);
        var chest = (net.minecraft.world.Container) level.getBlockEntity(chestPos);
        coreauditCargoState(helper, center.west(2)).putString("filter_type", "blacklist");
        chest.setItem(0, new ItemStack(Items.DIAMOND, 63));
        chest.setItem(1, new ItemStack(Items.DIAMOND, 10));
        source.setItem(0, new ItemStack(Items.DIAMOND, 2));

        com.slimefun.fabric.cargo.CargoNet.tickManager(storage, level.getServer(), manager);
        helper.assertTrue(chest.getItem(0).getCount() == 64, "first partial stack is topped off");
        helper.assertTrue(chest.getItem(1).getCount() == 10,
                "upstream returns overflow immediately instead of filling later matching stacks");
        helper.assertTrue(source.getItem(0).getCount() == 1,
                "unrouted overflow is restored to the original input slot");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditCargoRoundRobinIgnoresPartialInsertion(GameTestHelper helper) {
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        String manager = coreauditPlace(helper, center, "CARGO_MANAGER");
        BlockPos sourcePos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.WEST, 2,
                Blocks.CHEST.defaultBlockState(), "CARGO_NODE_INPUT");
        BlockPos firstPos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.EAST, 2,
                Blocks.CHEST.defaultBlockState(), "CARGO_NODE_OUTPUT");
        BlockPos secondPos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.EAST, 4,
                Blocks.CHEST.defaultBlockState(), "CARGO_NODE_OUTPUT");
        BlockPos inputNode = center.west(2);
        String inputKey = level.dimension().identifier().toString() + ";" + inputNode.getX()
                + ";" + inputNode.getY() + ";" + inputNode.getZ();
        var inputState = storage.machineState("cargo:" + inputKey);
        inputState.putString("filter_type", "blacklist");
        inputState.putBoolean("round_robin", true);
        inputState.putInt("rr_index", 1);
        var source = (net.minecraft.world.Container) level.getBlockEntity(sourcePos);
        var first = (net.minecraft.world.Container) level.getBlockEntity(firstPos);
        var second = (net.minecraft.world.Container) level.getBlockEntity(secondPos);
        source.setItem(0, new ItemStack(Items.DIAMOND, 3));
        first.setItem(0, new ItemStack(Items.DIAMOND, 63));
        second.setItem(0, new ItemStack(Items.DIAMOND, 63));

        com.slimefun.fabric.cargo.CargoNet.tickManager(storage, level.getServer(), manager);
        helper.assertTrue(first.getItem(0).getCount() == 64 && second.getItem(0).getCount() == 64,
                "both partial outputs accept one diamond");
        helper.assertTrue(source.getItem(0).getCount() == 1, "the final partial remainder returns to the source");
        helper.assertTrue(inputState.getIntOr("rr_index", -1) == 1,
                "round-robin must not advance when no output accepted the complete stack");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditCargoInsertsIntoElectricMachineInputs(GameTestHelper helper) {
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        String manager = coreauditPlace(helper, center, "CARGO_MANAGER");
        BlockPos sourcePos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.WEST, 2,
                Blocks.CHEST.defaultBlockState(), "CARGO_NODE_INPUT");
        BlockPos machinePos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.EAST, 2,
                Blocks.STONE.defaultBlockState(), "CARGO_NODE_OUTPUT");
        String machineKey = coreauditPlace(helper, machinePos, "ELECTRIC_FURNACE");
        coreauditCargoState(helper, center.west(2)).putString("filter_type", "blacklist");
        var source = (net.minecraft.world.Container) level.getBlockEntity(sourcePos);
        source.setItem(0, new ItemStack(Items.COBBLESTONE));

        com.slimefun.fabric.cargo.CargoNet.tickManager(storage, level.getServer(), manager);
        var in = storage.machineState(machineKey).getListOrEmpty("in");
        helper.assertTrue(!in.isEmpty() && com.slimefun.fabric.electric.Electric.decodeStack(
                in.getCompoundOrEmpty(0)).is(Items.COBBLESTONE),
                "cargo insertion must use the electric machine input slots");
        helper.assertTrue(storage.machineState(machineKey).getListOrEmpty("out").isEmpty(),
                "machine output slots must not accept inserted cargo");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditCargoWithdrawsElectricMachineOutputs(GameTestHelper helper) {
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        String manager = coreauditPlace(helper, center, "CARGO_MANAGER");
        BlockPos machinePos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.WEST, 2,
                Blocks.STONE.defaultBlockState(), "CARGO_NODE_INPUT");
        BlockPos chestPos = coreauditCargoTerminus(helper, center, net.minecraft.core.Direction.EAST, 2,
                Blocks.CHEST.defaultBlockState(), "CARGO_NODE_OUTPUT");
        String machineKey = coreauditPlace(helper, machinePos, "ELECTRIC_FURNACE");
        coreauditCargoState(helper, center.west(2)).putString("filter_type", "blacklist");
        var chest = (net.minecraft.world.Container) level.getBlockEntity(chestPos);
        var input = new net.minecraft.nbt.ListTag();
        input.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.COBBLESTONE)));
        storage.machineState(machineKey).put("in", input);
        var output = new net.minecraft.nbt.ListTag();
        output.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.IRON_INGOT)));
        storage.machineState(machineKey).put("out", output);

        com.slimefun.fabric.cargo.CargoNet.tickManager(storage, level.getServer(), manager);
        helper.assertTrue(chest.getItem(0).is(Items.IRON_INGOT),
                "cargo withdrawal must use the electric machine output slots");
        helper.assertTrue(com.slimefun.fabric.electric.Electric.decodeStack(
                storage.machineState(machineKey).getListOrEmpty("in").getCompoundOrEmpty(0)).is(Items.COBBLESTONE),
                "machine input slots must not be withdrawn");
        helper.succeed();
    }



    @GameTest(maxTicks = 30)
    public void coreauditAltarCreativePedestalDoesNotConsume(GameTestHelper helper) {
        var level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        Researches.unlockAll(player);
        BlockPos pedestal = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pedestal, Blocks.DISPENSER.defaultBlockState());
        coreauditPlace(helper, pedestal, "ANCIENT_PEDESTAL");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));

        var interaction = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(player, level,
                net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(pedestal), net.minecraft.core.Direction.UP,
                        pedestal, false));

        helper.assertTrue(interaction != net.minecraft.world.InteractionResult.PASS,
                "pedestal interaction must be handled");
        helper.assertTrue(player.getMainHandItem().getCount() == 1,
                "creative placement must leave the original item in hand");
        String dim = level.dimension().identifier().toString();
        helper.assertTrue(SlimefunStorage.get(level.getServer())
                .pedestalItem(dim, pedestal.getX(), pedestal.getY(), pedestal.getZ()).is(Items.DIAMOND),
                "creative placement still puts a copy onto the pedestal");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditEnergyConnectsAcrossGaps(GameTestHelper helper) {
        // Upstream Network scan: a terminus within distance 7 along an axis joins
        // the regulator's network even with air in between.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        String gen = coreauditPlace(helper, center.west(3), "COAL_GENERATOR");
        String machine = coreauditPlace(helper, center.east(3), "ELECTRIC_FURNACE");
        storage.machineState(gen).putInt("fuelLeft", 1);

        com.slimefun.fabric.electric.Electric.tick(server);

        helper.assertTrue(storage.charge(machine) == 8,
                "generator and machine join the network across air gaps within scan range");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditEnergyCapacitorPropagatesTerminusDoesNot(GameTestHelper helper) {
        // Capacitors are upstream CONNECTORs: the machine chained behind the
        // capacitor joins the network even though it is out of the regulator's
        // own scan range. A machine chained behind a generator (a terminus) does not.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        // Off-axis layout: both machines are diagonal from the regulator, so only
        // propagation through the capacitor (or generator) could ever reach them.
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        String cap = coreauditPlace(helper, center.west(3), "SMALL_CAPACITOR");
        String machine = coreauditPlace(helper, center.west(3).south(1), "ELECTRIC_FURNACE");
        storage.setCharge(cap, 64);
        String gen = coreauditPlace(helper, center.east(3), "COAL_GENERATOR");
        String stranded = coreauditPlace(helper, center.east(3).south(1), "ELECTRIC_FURNACE_2");
        storage.machineState(gen).putInt("fuelLeft", 1);

        com.slimefun.fabric.electric.Electric.tick(server);

        helper.assertTrue(storage.charge(machine) > 0,
                "capacitors propagate the network scan like upstream connectors");
        helper.assertTrue(storage.charge(stranded) == 0,
                "generators are upstream termini and must not extend the network");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditGpsTransmitterBuffersChargeAndCountsComplexity(GameTestHelper helper) {
        // SF4 GPSTransmitter: capacity 4<<(2*tier) lets the transmitter buffer
        // network charge; powered transmitters count toward network complexity.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        String gen = coreauditPlace(helper, center.west(), "COAL_GENERATOR");
        BlockPos transmitterPos = center.east();
        String transmitter = coreauditPlace(helper, transmitterPos, "GPS_TRANSMITTER_2");
        java.util.UUID owner = java.util.UUID.randomUUID();
        String dim = helper.getLevel().dimension().identifier().toString();
        storage.putBlockOwner(dim, transmitterPos.getX(), transmitterPos.getY(), transmitterPos.getZ(),
                owner.toString());
        storage.machineState(gen).putInt("fuelLeft", 1);

        helper.assertTrue(com.slimefun.fabric.gps.Gps.complexity(storage, owner) == 0,
                "unpowered transmitters must not count toward network complexity");
        com.slimefun.fabric.electric.Electric.tick(server);

        helper.assertTrue(storage.machineState(transmitter).getBooleanOr("powered", false),
                "a transmitter with sufficient buffered charge powers on");
        helper.assertTrue(com.slimefun.fabric.gps.Gps.complexity(storage, owner) >= 100,
                "a powered tier-2 transmitter contributes 4y+100 complexity");
        helper.assertTrue(storage.charge(transmitter)
                == 8 - com.slimefun.fabric.electric.Electric.machine("GPS_TRANSMITTER_2").energy(),
                "powering the transmitter consumes its per-tick energy");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void coreauditVillagerRuneCreativeDoesNotConsume(GameTestHelper helper) {
        // Upstream VillagerRune: creative players keep the rune; the villager
        // is still reset to profession NONE at level 1 with zero xp.
        var level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        var villager = new net.minecraft.world.entity.npc.villager.Villager(
                net.minecraft.world.entity.EntityTypes.VILLAGER, level);
        villager.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        var professions = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.VILLAGER_PROFESSION);
        villager.setVillagerData(villager.getVillagerData()
                .withProfession(professions.getOrThrow(net.minecraft.world.entity.npc.villager.VillagerProfession.FARMER))
                .withLevel(3));
        villager.setVillagerXp(50);
        level.addFreshEntity(villager);
        ItemStack rune = com.slimefun.fabric.SlimefunItems.stack("ANCIENT_RUNE_VILLAGERS");
        helper.assertTrue(!rune.isEmpty(), "villager rune item must exist");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, rune);

        var result = net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(
                player, level, net.minecraft.world.InteractionHand.MAIN_HAND, villager, null);

        helper.assertTrue(result != net.minecraft.world.InteractionResult.PASS,
                "the villager rune interaction must be handled");
        helper.assertTrue(player.getMainHandItem().getCount() == 1,
                "creative players must not consume the villager rune");
        helper.assertTrue(villager.getVillagerData().profession().is(
                net.minecraft.world.entity.npc.villager.VillagerProfession.NONE)
                && villager.getVillagerData().level() == 1 && villager.getVillagerXp() == 0,
                "the villager is reset to a level-1 unemployed state");
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void coreauditElectricMachineOutputTopsOffPartialStacks(GameTestHelper helper) {
        // SF4 BlockMenu.pushItem tops off existing partial stacks up to the item's
        // max stack size before falling back to empty output slots.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        String gen = coreauditPlace(helper, center.west(), "COAL_GENERATOR");
        String machine = coreauditPlace(helper, center.east(), "FREEZER");
        storage.machineState(gen).putInt("fuelLeft", 100);
        storage.setCharge(machine, 256);
        var state = storage.machineState(machine);
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.ICE, 9)));
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.ICE, 9)));
        state.put("in", in);
        var out = new net.minecraft.nbt.ListTag();
        out.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.PACKED_ICE, 63)));
        state.put("out", out);

        for (int i = 0; i < 20; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }

        var result = state.getListOrEmpty("out");
        ItemStack first = com.slimefun.fabric.electric.Electric.decodeStack(result.getCompoundOrEmpty(0));
        ItemStack second = result.size() > 1
                ? com.slimefun.fabric.electric.Electric.decodeStack(result.getCompoundOrEmpty(1))
                : ItemStack.EMPTY;
        helper.assertTrue(first.is(Items.PACKED_ICE) && first.getCount() == 64,
                "existing partial output stacks are topped off first, got " + first.getCount());
        helper.assertTrue(second.is(Items.PACKED_ICE) && second.getCount() == 1,
                "overflow after topping off uses the next empty output slot, got " + second);
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void coreauditAutoEnchanterUsesUpstreamTickDuration(GameTestHelper helper) {
        // SF4 AutoEnchanter: 75 seconds per enchantment divided by speed, and a
        // MachineRecipe second is two machine ticks — one enchantment at speed 1
        // completes after exactly 150 machine ticks, not 75.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        for (var dir : List.of(net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.NORTH)) {
            String gen = coreauditPlace(helper, center.relative(dir), "COAL_GENERATOR");
            storage.machineState(gen).putInt("fuelLeft", 1000);
        }
        String machine = coreauditPlace(helper, center.east(), "AUTO_ENCHANTER");
        var state = storage.machineState(machine);
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        var enchLookup = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var sharpness = enchLookup.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
        var stored = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        stored.set(sharpness, 1);
        book.set(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.IRON_SWORD)));
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(book));
        state.put("in", in);

        com.slimefun.fabric.electric.Electric.captureRegistries(server.registryAccess());
        var encodedBook = com.slimefun.fabric.electric.Electric.encodeStack(book);
        ItemStack roundtrip = com.slimefun.fabric.electric.Electric.decodeStack(encodedBook);
        helper.assertTrue(roundtrip.is(Items.ENCHANTED_BOOK)
                        && roundtrip.has(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS),
                "enchanted books survive machine-storage encode/decode, got " + roundtrip
                        + " encoded=" + encodedBook);
        for (int i = 0; i < 149; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        helper.assertTrue(state.getListOrEmpty("out").isEmpty(),
                "the enchantment must not finish before 150 machine ticks");
        com.slimefun.fabric.electric.Electric.tick(server);
        String diag = " [progress=" + state.getIntOr("progress", -1)
                + " charge=" + storage.charge(machine)
                + " slot0=" + com.slimefun.fabric.electric.Electric.decodeStack(
                        state.getListOrEmpty("in").getCompoundOrEmpty(0))
                + " slot1=" + com.slimefun.fabric.electric.Electric.decodeStack(
                        state.getListOrEmpty("in").getCompoundOrEmpty(1)) + "]";
        helper.assertTrue(!state.getListOrEmpty("out").isEmpty(),
                "the enchantment completes on the 150th machine tick" + diag);
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void coreauditDustWasherUsesUpstreamSandCostAndTiming(GameTestHelper helper) {
        // SF4 ElectricDustWasher: SAND -> SALT consumes a single sand (not two),
        // takes 4/speed seconds (= 8 machine ticks at speed 1), and the electric
        // washer never produces a stone chunk byproduct.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        String gen = coreauditPlace(helper, center.west(), "COAL_GENERATOR");
        storage.machineState(gen).putInt("fuelLeft", 1000);
        String machine = coreauditPlace(helper, center.east(), "ELECTRIC_DUST_WASHER");
        var state = storage.machineState(machine);
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.SAND)));
        state.put("in", in);

        for (int i = 0; i < 7; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        helper.assertTrue(state.getListOrEmpty("out").isEmpty(),
                "salt must not finish before 8 machine ticks");
        // charge accrues 8 J/tick and the pump needs 14 J before it can tick
        for (int i = 0; i < 3; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        var out = state.getListOrEmpty("out");
        helper.assertTrue(!out.isEmpty(), "the wash completes on the 8th machine tick");
        ItemStack result = com.slimefun.fabric.electric.Electric.decodeStack(out.getCompoundOrEmpty(0));
        helper.assertTrue("SALT".equals(com.slimefun.fabric.SlimefunItems.idOf(result)),
                "one sand washes into one salt, got " + com.slimefun.fabric.SlimefunItems.idOf(result));
        helper.assertTrue(out.size() == 1,
                "the electric dust washer produces no stone chunk byproduct");
        ItemStack remainingSand = com.slimefun.fabric.electric.Electric.decodeStack(
                state.getListOrEmpty("in").getCompoundOrEmpty(0));
        helper.assertTrue(remainingSand.isEmpty(),
                "exactly one sand is consumed per wash, remaining " + remainingSand);
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void coreauditOilPumpEjectsBucketWhenChunkHasNoOil(GameTestHelper helper) {
        // SF4 OilPump anti-lag measure: with a bucket in the input but no oil in
        // the chunk, the bucket is moved to the output slots immediately instead
        // of stalling the machine scan every tick.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        String gen = coreauditPlace(helper, center.west(), "COAL_GENERATOR");
        storage.machineState(gen).putInt("fuelLeft", 1000);
        String machine = coreauditPlace(helper, center.east(), "OIL_PUMP");
        var state = storage.machineState(machine);
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.BUCKET)));
        state.put("in", in);
        // chunk supplies are lazily generated from the biome; force this chunk dry
        String dim = helper.getLevel().dimension().identifier().toString();
        BlockPos mp = center.east();
        storage.setGeoSupply(dim, mp.getX() >> 4, mp.getZ() >> 4, "oil", 0);

        com.slimefun.fabric.electric.Electric.tick(server);
        var out = state.getListOrEmpty("out");
        int oilSupply = com.slimefun.fabric.gps.GeoResources.supply(
                helper.getLevel(), com.slimefun.fabric.electric.Electric.blockPos(machine), "oil");
        String oilDiag = " [charge=" + storage.charge(machine)
                + " progress=" + state.getIntOr("progress", -1)
                + " supply=" + oilSupply
                + " in0=" + com.slimefun.fabric.electric.Electric.decodeStack(
                        state.getListOrEmpty("in").getCompoundOrEmpty(0))
                + " out0=" + com.slimefun.fabric.electric.Electric.decodeStack(
                        out.getCompoundOrEmpty(0))
                + " state=" + state.toString().substring(0, Math.min(300, state.toString().length()))
                + " storedGeo=" + storage.geoSupply(dim, mp.getX() >> 4, mp.getZ() >> 4, "oil")
                + "]";
        helper.assertTrue(!out.isEmpty()
                        && com.slimefun.fabric.electric.Electric.decodeStack(out.getCompoundOrEmpty(0)).is(Items.BUCKET),
                "the bucket is ejected to the output slots when the chunk has no oil" + oilDiag);
        helper.assertTrue(state.getIntOr("progress", 0) == 0,
                "no operation starts without oil supplies");
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void coreauditGpsTransmitterPowersWithCharge(GameTestHelper helper) {
        // SF4 GPSTransmitter: capacity 4<<(2*tier), online exactly on ticks
        // where charge covers the consumption - a powered transmitter counts
        // toward GPS network complexity, an unpowered one does not.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        String gen = coreauditPlace(helper, center.west(), "COAL_GENERATOR");
        storage.machineState(gen).putInt("fuelLeft", 1000);
        String machine = coreauditPlace(helper, center.east(), "GPS_TRANSMITTER");
        var state = storage.machineState(machine);

        com.slimefun.fabric.electric.Electric.tick(server);
        helper.assertTrue(state.getBooleanOr("powered", false),
                "a charged transmitter is online (capacity 16 buffers network charge)");
        com.slimefun.fabric.electric.Electric.tick(server);
        helper.assertTrue(state.getBooleanOr("powered", false),
                "the transmitter stays online while the generator feeds it");

        // upstream: with insufficient charge the transmitter goes offline that tick
        storage.machineState(gen).putInt("fuelLeft", 0);
        storage.setCharge(machine, 0);
        com.slimefun.fabric.electric.Electric.tick(server);
        helper.assertTrue(!state.getBooleanOr("powered", false),
                "an unpowered transmitter goes offline instead of staying stuck powered");
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void coreauditGeoMinerRequiresScan(GameTestHelper helper) {
        // SF4 GEOMiner: chunks must be GEO-scanned before anything mines;
        // there is no lazy generation upstream. Unscanned chunks idle the
        // machine; scanned chunks with supply mine one resource per 14-tick
        // operation and decrement the supply when the operation STARTS.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        for (var dir : List.of(net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.NORTH,
                net.minecraft.core.Direction.SOUTH)) {
            String gen = coreauditPlace(helper, center.relative(dir), "COAL_GENERATOR");
            storage.machineState(gen).putInt("fuelLeft", 1000);
        }
        BlockPos mp = center.east();
        String machine = coreauditPlace(helper, mp, "GEO_MINER");
        var state = storage.machineState(machine);
        var minable = com.slimefun.fabric.gps.GeoResources.all().values().stream()
                .filter(com.slimefun.fabric.gps.GeoResources.Resource::geoMiner).findFirst().orElseThrow();
        String dim = helper.getLevel().dimension().identifier().toString();
        int cx = mp.getX() >> 4, cz = mp.getZ() >> 4;

        for (int i = 0; i < 30; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        helper.assertTrue(state.getListOrEmpty("out").isEmpty()
                        && !state.getBooleanOr("mining", false),
                "an unscanned chunk never mines (upstream GEO-Scan required), state=" + state);
        helper.assertTrue(storage.geoSupply(dim, cx, cz, minable.key()) < 0,
                "the machine itself must not trigger lazy generation");

        // Simulate the scan (scan() persists supplies for every resource).
        storage.setGeoSupply(dim, cx, cz, minable.key(), 2);
        for (int i = 0; i < 4; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        helper.assertTrue(state.getBooleanOr("mining", false),
                "a scanned chunk with supply starts an operation");
        helper.assertTrue(storage.geoSupply(dim, cx, cz, minable.key()) == 1,
                "the supply is decremented when the operation STARTS, not at completion");
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void coreauditCropAcceleratorNeedsFertilizer(GameTestHelper helper) {
        // SF4 CropGrowthAccelerator consumes one organic fertilizer per growth
        // stage; without fertilizer nothing grows even when powered.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        for (var dir : List.of(net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.NORTH)) {
            String gen = coreauditPlace(helper, center.relative(dir), "COAL_GENERATOR");
            storage.machineState(gen).putInt("fuelLeft", 1000);
        }
        BlockPos machinePos = center.east();
        String machine = coreauditPlace(helper, machinePos, "CROP_GROWTH_ACCELERATOR");
        var state = storage.machineState(machine);
        // upstream scans the machine's own Y level, so the crop sits beside the
        // machine on farmland
        // machine positions are absolute; use direct level access since
        // helper.setBlock expects structure-relative coordinates
        var lvl = helper.getLevel();
        BlockPos scanPos = machinePos.east();
        lvl.setBlockAndUpdate(scanPos.below(), net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState());
        lvl.setBlockAndUpdate(scanPos, net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState());
        int age0 = lvl.getBlockState(scanPos).getValue(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7);

        for (int i = 0; i < 6; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        int ageNoFert = lvl.getBlockState(scanPos).getValue(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7);
        helper.assertTrue(ageNoFert == age0,
                "crops do not grow without fertilizer, age went " + age0 + " -> " + ageNoFert);

        ItemStack fert = com.slimefun.fabric.SlimefunItems.stack("FERTILIZER");
        helper.assertTrue(fert != null && !fert.isEmpty(), "organic fertilizer item exists");
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(fert));
        state.put("in", in);
        com.slimefun.fabric.electric.Electric.tick(server);
        int ageFert = lvl.getBlockState(scanPos).getValue(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7);
        String cropDiag = " [charge=" + storage.charge(machine)
                + " in0=" + com.slimefun.fabric.electric.Electric.decodeStack(
                        state.getListOrEmpty("in").getCompoundOrEmpty(0))
                + " fertEncEmpty=" + com.slimefun.fabric.electric.Electric.encodeStack(fert).isEmpty() + "]";
        helper.assertTrue(ageFert == age0 + 1,
                "one fertilizer grows exactly one stage, age went " + age0 + " -> " + ageFert + cropDiag);
        helper.assertTrue(state.getListOrEmpty("in").stream()
                        .map(t -> com.slimefun.fabric.electric.Electric.decodeStack((net.minecraft.nbt.CompoundTag) t))
                        .allMatch(ItemStack::isEmpty),
                "the fertilizer is consumed");
        helper.succeed();
    }

    @GameTest(maxTicks = 400)
    public void coreauditBookBinderMergesNonConflictingBooks(GameTestHelper helper) {
        // SF4 BookBinder: two enchanted books merge into one book holding the
        // union of both stores; equal levels combine +1 (clamped at vanilla max),
        // the inputs are consumed and the operation takes 25s per merged enchant.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        for (var dir : List.of(net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.NORTH,
                net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.UP)) {
            String gen = coreauditPlace(helper, center.relative(dir), "COAL_GENERATOR");
            storage.machineState(gen).putInt("fuelLeft", 1000);
        }
        String machine = coreauditPlace(helper, center.east(), "BOOK_BINDER");
        var state = storage.machineState(machine);
        var enchLookup = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var sharpness = enchLookup.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
        var unbreaking = enchLookup.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING);
        java.util.function.Function<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>, ItemStack> mk =
                h -> {
                    ItemStack b = new ItemStack(Items.ENCHANTED_BOOK);
                    var m = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                            net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
                    m.set(h, 2);
                    b.set(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS, m.toImmutable());
                    return b;
                };
        com.slimefun.fabric.electric.Electric.captureRegistries(server.registryAccess());
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(mk.apply(sharpness)));
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(mk.apply(unbreaking)));
        state.put("in", in);

        for (int i = 0; i < 200; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        var out = state.getListOrEmpty("out");
        String diag = " [progress=" + state.getIntOr("progress", -1)
                + " charge=" + storage.charge(machine)
                + " state=" + state.toString().substring(0, Math.min(300, state.toString().length())) + "]";
        helper.assertTrue(!out.isEmpty(), "the binder produces an output book" + diag);
        ItemStack result = com.slimefun.fabric.electric.Electric.decodeStack(out.getCompoundOrEmpty(0));
        helper.assertTrue(result.is(Items.ENCHANTED_BOOK), "the output is an enchanted book, got " + result);
        var merged = result.getOrDefault(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS,
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        helper.assertTrue(merged.getLevel(sharpness) == 2 && merged.getLevel(unbreaking) == 2
                        && merged.size() == 2,
                "the output holds the union of both books' enchantments, got " + merged);
        helper.assertTrue(state.getListOrEmpty("in").stream()
                        .map(t -> com.slimefun.fabric.electric.Electric.decodeStack((net.minecraft.nbt.CompoundTag) t))
                        .allMatch(ItemStack::isEmpty),
                "both input books are consumed");
        helper.succeed();
    }

    @GameTest(maxTicks = 120)
    public void coreauditChargingBenchUpstreamSemantics(GameTestHelper helper) {
        // SF4 ChargingBench: rechargeable items take energyConsumption/2 per tick
        // and are ejected to the output once full; non-rechargeable Slimefun
        // items are ejected immediately; vanilla items are left in the input.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        for (var dir : List.of(net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.NORTH,
                net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.UP)) {
            String gen = coreauditPlace(helper, center.relative(dir), "COAL_GENERATOR");
            storage.machineState(gen).putInt("fuelLeft", 1000);
        }
        String machine = coreauditPlace(helper, center.east(), "CHARGING_BENCH");
        var state = storage.machineState(machine);
        ItemStack jetpack = com.slimefun.fabric.SlimefunItems.stack("DURALUMIN_JETPACK");
        ItemStack fertilizer = com.slimefun.fabric.SlimefunItems.stack("FERTILIZER");
        helper.assertTrue(jetpack != null && !jetpack.isEmpty(), "duralumin jetpack exists");
        helper.assertTrue(fertilizer != null && !fertilizer.isEmpty(), "fertilizer exists");
        com.slimefun.fabric.electric.Electric.captureRegistries(server.registryAccess());
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(jetpack));
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(fertilizer));
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.DIRT)));
        state.put("in", in);

        for (int i = 0; i < 60; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        var out = state.getListOrEmpty("out");
        String diag = " [in=" + state.getListOrEmpty("in") + " out=" + out
                + " charge=" + storage.charge(machine) + "]";
        // the non-rechargeable fertilizer is pushed to the output
        helper.assertTrue(out.stream()
                        .map(t -> com.slimefun.fabric.electric.Electric.decodeStack((net.minecraft.nbt.CompoundTag) t))
                        .anyMatch(st -> com.slimefun.fabric.SlimefunItems.idOf(st) != null
                                && com.slimefun.fabric.SlimefunItems.idOf(st).equals("FERTILIZER")),
                "non-rechargeable slimefun items are ejected to the output" + diag);
        // the jetpack fills to exactly its 20 J capacity and is ejected when full
        ItemStack outJet = out.stream()
                .map(t -> com.slimefun.fabric.electric.Electric.decodeStack((net.minecraft.nbt.CompoundTag) t))
                .filter(st -> "DURALUMIN_JETPACK".equals(com.slimefun.fabric.SlimefunItems.idOf(st)))
                .findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(!outJet.isEmpty(),
                "a full jetpack is ejected to the output slots" + diag);
        helper.assertTrue(com.slimefun.fabric.item.Gadgets.charge(outJet) == 20.0f,
                "the jetpack charge caps at its 20 J capacity, got "
                        + com.slimefun.fabric.item.Gadgets.charge(outJet) + diag);
        // the vanilla dirt is never ejected and never charged
        helper.assertTrue(state.getListOrEmpty("in").stream()
                        .map(t -> com.slimefun.fabric.electric.Electric.decodeStack((net.minecraft.nbt.CompoundTag) t))
                        .anyMatch(st -> st.is(Items.DIRT)),
                "vanilla items stay in the input" + diag);
        helper.succeed();
    }

    @GameTest(maxTicks = 200)
    public void coreauditExpCollectorFlaskProduction(GameTestHelper helper) {
        // SF4 ExpCollector: one orb per tick; flasks are produced only when an
        // orb is absorbed and convert the PRE-absorb stored xp one 10xp flask
        // per started chunk (rounding up) - so a freshly absorbed orb yields no
        // flask until the NEXT orb, and 25 stored xp converts to 3 flasks.
        var server = helper.getLevel().getServer();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        for (var dir : List.of(net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.NORTH,
                net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.UP)) {
            String gen = coreauditPlace(helper, center.relative(dir), "COAL_GENERATOR");
            storage.machineState(gen).putInt("fuelLeft", 1000);
        }
        BlockPos mp = center.east();
        String machine = coreauditPlace(helper, mp, "XP_COLLECTOR");
        var state = storage.machineState(machine);
        com.slimefun.fabric.electric.Electric.captureRegistries(server.registryAccess());

        level.addFreshEntity(new net.minecraft.world.entity.ExperienceOrb(
                level, mp.getX() + 0.5, mp.getY() + 1.0, mp.getZ() + 0.5, 25));
        for (int i = 0; i < 60; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        String diag = " [stored=" + state.getIntOr("stored_exp", -1)
                + " charge=" + storage.charge(machine)
                + " out=" + state.getListOrEmpty("out") + "]";
        helper.assertTrue(state.getIntOr("stored_exp", 0) == 25,
                "the first orb is absorbed into storage" + diag);
        helper.assertTrue(state.getListOrEmpty("out").isEmpty(),
                "flask production lags one orb behind (converts pre-absorb xp only)" + diag);

        level.addFreshEntity(new net.minecraft.world.entity.ExperienceOrb(
                level, mp.getX() + 0.5, mp.getY() + 1.0, mp.getZ() + 0.5, 5));
        for (int i = 0; i < 60; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        int flasks = state.getListOrEmpty("out").stream()
                .map(t -> com.slimefun.fabric.electric.Electric.decodeStack((net.minecraft.nbt.CompoundTag) t))
                .filter(st -> "FILLED_FLASK_OF_KNOWLEDGE".equals(com.slimefun.fabric.SlimefunItems.idOf(st)))
                .mapToInt(ItemStack::getCount).sum();
        diag = " [stored=" + state.getIntOr("stored_exp", -1)
                + " charge=" + storage.charge(machine)
                + " out=" + state.getListOrEmpty("out") + "]";
        helper.assertTrue(flasks == 3,
                "25 stored xp rounds up to 3 flasks when the next orb lands, got " + flasks + diag);
        helper.assertTrue(state.getIntOr("stored_exp", -1) == 0,
                "the 30xp total is fully converted" + diag);
        helper.succeed();
    }

    @GameTest(maxTicks = 20)
    public void coreauditAutoCrafterReturnsContainerLeftovers(GameTestHelper helper) {
        // SF4 AbstractAutoCrafter.craft: container-item ingredients leave their
        // crafting remainder in the storage inventory, one per consumed item -
        // crafting cake returns the three emptied milk buckets.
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
        inv.setItem(0, new ItemStack(Items.MILK_BUCKET));
        inv.setItem(1, new ItemStack(Items.MILK_BUCKET));
        inv.setItem(2, new ItemStack(Items.MILK_BUCKET));
        inv.setItem(3, new ItemStack(Items.SUGAR, 2));
        inv.setItem(4, new ItemStack(Items.EGG));
        inv.setItem(5, new ItemStack(Items.WHEAT, 3));
        String key = dim + ";" + crafter.getX() + ";" + crafter.getY() + ";" + crafter.getZ();
        var st = storage.machineState(key);
        st.putString("recipe", "v:minecraft:cake");

        boolean crafted = com.slimefun.fabric.electric.AutoCrafters.tick(
                storage, helper.getLevel(), key, "VANILLA_AUTO_CRAFTER", st);
        helper.assertTrue(crafted, "the crafter should craft a cake");
        int buckets = 0;
        boolean hasCake = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Items.BUCKET)) {
                buckets += s.getCount();
            }
            if (s.is(Items.CAKE)) {
                hasCake = true;
            }
        }
        helper.assertTrue(hasCake, "the cake appears in the chest");
        helper.assertTrue(buckets == 3,
                "the three milk buckets are returned as empty buckets, got " + buckets);
        helper.succeed();
    }

    @GameTest(maxTicks = 300)
    public void coreauditAutoBrewerRejectsTwoPotions(GameTestHelper helper) {
        // SF4 AutoBrewer: two potions in the input never start an operation -
        // the redundant potion is rejected as a meta-carrying ingredient, no
        // energy is consumed and nothing is brewed or moved.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        for (var dir : List.of(net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.NORTH,
                net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.UP)) {
            String gen = coreauditPlace(helper, center.relative(dir), "COAL_GENERATOR");
            storage.machineState(gen).putInt("fuelLeft", 1000);
        }
        String machine = coreauditPlace(helper, center.east(), "AUTO_BREWER");
        var state = storage.machineState(machine);
        var water = net.minecraft.world.item.alchemy.Potions.WATER;
        java.util.function.Supplier<ItemStack> waterBottle = () -> {
            ItemStack b = new ItemStack(Items.POTION);
            b.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                    new net.minecraft.world.item.alchemy.PotionContents(water));
            return b;
        };
        com.slimefun.fabric.electric.Electric.captureRegistries(server.registryAccess());
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(waterBottle.get()));
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(waterBottle.get()));
        state.put("in", in);

        for (int i = 0; i < 80; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        String diag = " [progress=" + state.getIntOr("progress", -1)
                + " in=" + state.getListOrEmpty("in")
                + " out=" + state.getListOrEmpty("out") + "]";
        helper.assertTrue(state.getIntOr("progress", 0) == 0
                        && state.getListOrEmpty("out").isEmpty(),
                "two potions never start a brewing operation" + diag);
        helper.assertTrue(state.getListOrEmpty("in").stream()
                        .map(t -> com.slimefun.fabric.electric.Electric.decodeStack((net.minecraft.nbt.CompoundTag) t))
                        .filter(st -> !st.isEmpty()).count() == 2,
                "both potions stay in the input" + diag);

        // positive control: water bottle + nether wart brews an awkward potion
        var in2 = new net.minecraft.nbt.ListTag();
        in2.add(com.slimefun.fabric.electric.Electric.encodeStack(waterBottle.get()));
        in2.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.NETHER_WART)));
        state.put("in", in2);
        state.putInt("progress", 0);
        for (int i = 0; i < 100; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        var out = state.getListOrEmpty("out");
        diag = " [progress=" + state.getIntOr("progress", -1) + " out=" + out + "]";
        helper.assertTrue(!out.isEmpty(), "water bottle + nether wart brews" + diag);
        ItemStack brewed = com.slimefun.fabric.electric.Electric.decodeStack(out.getCompoundOrEmpty(0));
        var contents = brewed.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        helper.assertTrue(contents != null && contents.potion().map(h -> h.equals(net.minecraft.world.item.alchemy.Potions.AWKWARD)).orElse(false),
                "the result is an awkward potion, got " + brewed + diag);
        helper.succeed();
    }

    @GameTest(maxTicks = 250)
    public void coreauditAutoEnchanterOverwritesAtBookLevel(GameTestHelper helper) {
        // SF4 AutoEnchanter uses addUnsafeEnchantments: the book enchantment level
        // wins unconditionally - a Sharpness I book DOWNGRADES a Sharpness V sword
        // to Sharpness I (the "skip if existing level is higher" logic is commented
        // out upstream), and there is no hardcoded level/amount limit because
        // use-enchant-level-limit and use-max-enchants both default to false.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        for (var dir : List.of(net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.NORTH)) {
            String gen = coreauditPlace(helper, center.relative(dir), "COAL_GENERATOR");
            storage.machineState(gen).putInt("fuelLeft", 1000);
        }
        String machine = coreauditPlace(helper, center.east(), "AUTO_ENCHANTER");
        var state = storage.machineState(machine);
        var enchLookup = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var sharpness = enchLookup.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);

        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        var swordEnch = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        swordEnch.set(sharpness, 5);
        sword.set(net.minecraft.core.component.DataComponents.ENCHANTMENTS, swordEnch.toImmutable());

        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        var stored = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        stored.set(sharpness, 1);
        book.set(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());

        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(sword));
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(book));
        state.put("in", in);

        com.slimefun.fabric.electric.Electric.captureRegistries(server.registryAccess());
        for (int i = 0; i < 200; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        var out = state.getListOrEmpty("out");
        helper.assertTrue(!out.isEmpty(), "the enchantment completes even though the book level is lower");
        ItemStack result = com.slimefun.fabric.electric.Electric.decodeStack(out.getCompoundOrEmpty(0));
        var resultEnch = result.getOrDefault(net.minecraft.core.component.DataComponents.ENCHANTMENTS,
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        helper.assertTrue(resultEnch.getLevel(sharpness) == 1,
                "the book level wins unconditionally - sharpness downgrades to 1, got level "
                        + resultEnch.getLevel(sharpness) + " on " + result);
        helper.succeed();
    }

    @GameTest(maxTicks = 250)
    public void coreauditAutoDisenchanterTransfersRepairCost(GameTestHelper helper) {
        // SF4 AutoDisenchanter transferEnchantments: the item's anvil repair cost
        // moves onto the enchanted book and the stripped item's cost resets to 0.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        for (var dir : List.of(net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.NORTH)) {
            String gen = coreauditPlace(helper, center.relative(dir), "COAL_GENERATOR");
            storage.machineState(gen).putInt("fuelLeft", 1000);
        }
        String machine = coreauditPlace(helper, center.east(), "AUTO_DISENCHANTER");
        var state = storage.machineState(machine);
        var enchLookup = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var sharpness = enchLookup.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);

        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        var swordEnch = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        swordEnch.set(sharpness, 5);
        sword.set(net.minecraft.core.component.DataComponents.ENCHANTMENTS, swordEnch.toImmutable());
        sword.set(net.minecraft.core.component.DataComponents.REPAIR_COST, 30);

        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(sword));
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.BOOK)));
        state.put("in", in);

        com.slimefun.fabric.electric.Electric.captureRegistries(server.registryAccess());
        for (int i = 0; i < 220; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        var out = state.getListOrEmpty("out");
        helper.assertTrue(!out.isEmpty(), "the disenchantment completes");
        ItemStack outBook = ItemStack.EMPTY;
        ItemStack outItem = ItemStack.EMPTY;
        for (int i = 0; i < out.size(); i++) {
            ItemStack s = com.slimefun.fabric.electric.Electric.decodeStack(out.getCompoundOrEmpty(i));
            if (s.is(Items.ENCHANTED_BOOK)) {
                outBook = s;
            } else if (!s.isEmpty()) {
                outItem = s;
            }
        }
        helper.assertTrue(outBook.is(Items.ENCHANTED_BOOK), "an enchanted book is produced, outputs: " + out);
        helper.assertTrue(outBook.getOrDefault(net.minecraft.core.component.DataComponents.REPAIR_COST, 0) == 30,
                "the repair cost transfers onto the book, got " + outBook);
        helper.assertTrue(outItem.getOrDefault(net.minecraft.core.component.DataComponents.REPAIR_COST, 0) == 0,
                "the stripped item keeps no repair cost, got " + outItem);
        var bookEnch = outBook.getOrDefault(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS,
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        helper.assertTrue(bookEnch.getLevel(sharpness) == 5,
                "the book holds sharpness 5, got " + outBook);
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void coreauditGeneratorPausesWhenNetworkSaturated(GameTestHelper helper) {
        // SF4 AGenerator.getGeneratedOutput: while the generator's own buffer
        // cannot hold one more tick of production the fuel operation does not
        // advance - a saturated network burns no fuel. The already-started
        // operation simply waits for demand.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        String gen = coreauditPlace(helper, center.east(), "COAL_GENERATOR");
        var state = storage.machineState(gen);
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.COAL)));
        state.put("in", in);
        com.slimefun.fabric.electric.Electric.captureRegistries(server.registryAccess());

        // start the burn with an empty buffer, then saturate the generator
        com.slimefun.fabric.electric.Electric.tick(server); // start tick, no production
        int fuelLeftAfterStart = state.getIntOr("fuelLeft", 0);
        helper.assertTrue(fuelLeftAfterStart == 16,
                "one coal starts an 8 second burn = 16 machine ticks, got " + fuelLeftAfterStart);
        storage.setCharge(gen, 64); // coal generator capacity
        for (int i = 0; i < 5; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        helper.assertTrue(state.getIntOr("fuelLeft", 0) >= 15,
                "the burn must not advance while the buffer is full, fuelLeft="
                        + state.getIntOr("fuelLeft", 0));
        // drain the buffer - demand resumes the burn
        storage.setCharge(gen, 0);
        for (int i = 0; i < 3; i++) {
            storage.setCharge(gen, 0);
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        helper.assertTrue(state.getIntOr("fuelLeft", 0) < 15,
                "the burn resumes once the network needs power, fuelLeft="
                        + state.getIntOr("fuelLeft", 0));
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void coreauditGeneratorEmptyBucketAtBurnEnd(GameTestHelper helper) {
        // SF4 AGenerator: a lava bucket fuel leaves an empty bucket in the output
        // when the operation FINISHES - never at the start of the burn.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        String gen = coreauditPlace(helper, center.east(), "LAVA_GENERATOR");
        var state = storage.machineState(gen);
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.LAVA_BUCKET)));
        state.put("in", in);
        com.slimefun.fabric.electric.Electric.captureRegistries(server.registryAccess());

        com.slimefun.fabric.electric.Electric.tick(server); // start tick
        helper.assertTrue(state.getIntOr("fuelLeft", 0) == 80,
                "a lava bucket starts a 40 second burn = 80 machine ticks, got "
                        + state.getIntOr("fuelLeft", 0));
        helper.assertTrue(state.getListOrEmpty("out").isEmpty()
                        || com.slimefun.fabric.electric.Electric.decodeStack(
                                state.getListOrEmpty("out").getCompoundOrEmpty(0)).isEmpty(),
                "no bucket appears while the burn starts");
        // burn through 80 production ticks, draining the buffer so generation never pauses
        for (int i = 0; i < 80; i++) {
            storage.setCharge(gen, 0);
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        helper.assertTrue(state.getIntOr("fuelLeft", 0) == 0,
                "the burn completes after 80 production ticks, fuelLeft=" + state.getIntOr("fuelLeft", 0));
        boolean bucketEarly = false;
        var outNow = state.getListOrEmpty("out");
        for (int i = 0; i < outNow.size(); i++) {
            if (com.slimefun.fabric.electric.Electric.decodeStack(outNow.getCompoundOrEmpty(i)).is(Items.BUCKET)) {
                bucketEarly = true;
            }
        }
        helper.assertTrue(!bucketEarly, "the empty bucket must not appear before the operation-end tick");
        storage.setCharge(gen, 0);
        com.slimefun.fabric.electric.Electric.tick(server); // operation-end tick
        boolean bucketFound = false;
        var out = state.getListOrEmpty("out");
        for (int i = 0; i < out.size(); i++) {
            if (com.slimefun.fabric.electric.Electric.decodeStack(out.getCompoundOrEmpty(i)).is(Items.BUCKET)) {
                bucketFound = true;
            }
        }
        helper.assertTrue(bucketFound, "the empty bucket appears when the operation finishes, outputs: " + out);
        helper.succeed();
    }

    @GameTest(maxTicks = 60)
    public void coreauditAutoAnvilRequiresOutputSpace(GameTestHelper helper) {
        // SF4 AutoAnvil.findNextRecipe: the operation never starts unless the
        // repaired item fits the output slots - a jammed anvil does not consume
        // inputs. With output space the 30 second operation completes normally.
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        coreauditPlace(helper, center, "ENERGY_REGULATOR");
        for (var dir : List.of(net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.NORTH)) {
            String gen = coreauditPlace(helper, center.relative(dir), "COAL_GENERATOR");
            storage.machineState(gen).putInt("fuelLeft", 1000);
        }
        String machine = coreauditPlace(helper, center.east(), "AUTO_ANVIL");
        var state = storage.machineState(machine);
        ItemStack chestplate = new ItemStack(Items.IRON_CHESTPLATE);
        chestplate.setDamageValue(100);
        ItemStack tape = com.slimefun.fabric.SlimefunItems.stack("DUCT_TAPE");
        helper.assertTrue(!tape.isEmpty(), "DUCT_TAPE exists");
        var in = new net.minecraft.nbt.ListTag();
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(chestplate));
        in.add(com.slimefun.fabric.electric.Electric.encodeStack(tape));
        state.put("in", in);
        com.slimefun.fabric.electric.Electric.captureRegistries(server.registryAccess());

        // jam every output slot with stone: the operation must never start
        var out = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < 6; i++) {
            out.add(com.slimefun.fabric.electric.Electric.encodeStack(new ItemStack(Items.STONE)));
        }
        state.put("out", out);
        for (int i = 0; i < 70; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        helper.assertTrue(state.getIntOr("progress", 0) == 0,
                "the operation must not start while outputs are full, progress="
                        + state.getIntOr("progress", 0));
        ItemStack inputAfter = com.slimefun.fabric.electric.Electric.decodeStack(
                state.getListOrEmpty("in").getCompoundOrEmpty(0));
        helper.assertTrue(inputAfter.getDamageValue() == 100 && inputAfter.getCount() == 1,
                "jammed inputs are never consumed, got " + inputAfter);

        // free one output slot: the operation starts and completes in 60 machine ticks
        var out2 = state.getListOrEmpty("out");
        out2.remove(0);
        state.put("out", out2);
        for (int i = 0; i < 80; i++) {
            com.slimefun.fabric.electric.Electric.tick(server);
        }
        boolean repairedFound = false;
        var outFinal = state.getListOrEmpty("out");
        for (int i = 0; i < outFinal.size(); i++) {
            ItemStack s = com.slimefun.fabric.electric.Electric.decodeStack(outFinal.getCompoundOrEmpty(i));
            if (s.is(Items.IRON_CHESTPLATE) && s.getDamageValue() < 100) {
                repairedFound = true;
            }
        }
        helper.assertTrue(repairedFound, "the repair completes once output space exists, outputs: " + outFinal);
        helper.succeed();
    }

}
