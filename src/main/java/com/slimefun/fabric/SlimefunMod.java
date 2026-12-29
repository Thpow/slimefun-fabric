package com.slimefun.fabric;

import com.slimefun.fabric.api.SlimefunAddon;
import net.minecraft.core.BlockPos;
import com.slimefun.fabric.api.SlimefunAddonRegistry;
import com.slimefun.fabric.crafting.AncientAltar;
import com.slimefun.fabric.crafting.Machines;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.item.Behaviors;
import com.slimefun.fabric.item.PortableCrafter;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Slimetech New Horizons. Retains the original registry and world-save namespace.
 * Server-side only: vanilla clients can join and play.
 */
public final class SlimefunMod implements ModInitializer {

    public static final String MOD_ID = "slimefun";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        GalactifunChunkGenerator.register();
        // Research gate (SF4 canUse): registered first so a locked slimefun
        // block/item interaction fails before any other handler runs.
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register(
                (player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            String bid = SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (bid != null && !Researches.isUnlocked(player, bid)) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "You don't have the required research to use " + bid + "."));
                return net.minecraft.world.InteractionResult.FAIL;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register(
                (player, level, hand) -> {
            var stack = player.getItemInHand(hand);
            // SlimefunGuideItem: right-clicking the guide book opens the guide.
            if (isGuideBook(stack)
                    && player instanceof net.minecraft.server.level.ServerPlayer sp) {
                com.slimefun.fabric.guide.GuideGui.open(sp);
                return net.minecraft.world.InteractionResult.CONSUME;
            }
            String iid = SlimefunItems.idOf(stack);
            if (iid != null && !Researches.isUnlocked(player, iid)) {
                if (player instanceof net.minecraft.server.level.ServerPlayer sp2) {
                    Researches.Research rr = Researches.ofItem(iid);
                    sp2.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                            "You do not have the knowledge to use this. Research it first"
                                    + (rr != null ? " (" + rr.name() + ", "
                                    + rr.cost() + " XP levels — see the Horizons Field Guide)" : ".")));
                }
                return net.minecraft.world.InteractionResult.FAIL;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        // guide.receive-on-first-join: new players get the guide book.
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> {
            SlimefunStorage st = SlimefunStorage.get(server);
            if (st.markJoined(handler.getPlayer().getUUID())) {
                var book = guideBook();
                if (!handler.getPlayer().getInventory().add(book)) {
                    handler.getPlayer().drop(book, false,
                            net.minecraft.util.Prediction.SERVER_ONLY);
                }
            }
        });
        // ChatInput.waitForPlayer: pending chat input swallows the next message.
        net.fabricmc.fabric.api.message.v1.ServerMessageEvents.ALLOW_CHAT_MESSAGE.register(
                (message, sender, params) -> ChatInput.handleMessage(sender, message.signedBody().content()));
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> {
                    ChatInput.drop(handler.getPlayer());
                    SignInput.clear(handler.getPlayer());
                    com.slimefun.fabric.guide.GuideGui.disconnect(handler.getPlayer());
                });
        SlimefunData.init();
        // Finish building one catalog before taking any registry snapshots.
        SlimefunData.loadLegacyContent();
        Addons.loadToggles();
        com.slimefun.fabric.item.Gadgets.load(SlimefunData.electric);
        Talismans.load(SlimefunData.talismans);
        MobDrops.init();
        MobDrops.register();
        SlimefunAddonRegistry addonRegistry = new SlimefunAddonRegistry();
        new com.slimefun.fabric.addons.GeneticChickengineering().onSlimefunRegister(addonRegistry);
        new com.slimefun.fabric.addons.MobCapturerMechanics().onSlimefunRegister(addonRegistry);
        new com.slimefun.fabric.addons.RelicsOfCthoniaMechanics().onSlimefunRegister(addonRegistry);
        new com.slimefun.fabric.addons.RelicDrops().onSlimefunRegister(addonRegistry);
        // Older servers may also have third-party registrations on the classpath.
        for (SlimefunAddon addon : FabricLoader.getInstance().getEntrypoints("slimefun:addon", SlimefunAddon.class)) {
            addon.onSlimefunRegister(addonRegistry);
        }
        SlimefunItems.init();
        SlimefunRecipes.init();
        KitchenMechanics.register();
        com.slimefun.fabric.electric.Electric.init();
        com.slimefun.fabric.electric.Electric.register();
        Researches.init();
        Researches.register();
        Machines.init();
        Machines.register();
        Mechanics.init();
        Mechanics.register();
        com.slimefun.fabric.guide.GuideIndex.init();
        DataLint.run();
        new SoulJarMechanics().onInitialize();
        new ExoticGardenMechanics().onInitialize();
        new CultivationMechanics().onInitialize();
        // upstream CultivationLeaves break: 20% chance of the tree sapling, nothing else.
        // BEFORE is used because the storage id is removed by the destroy path
        // before AFTER fires; the roll is cached per-position for the AFTER drop.
        java.util.Map<String, String> cltLeafRolls = new java.util.concurrent.ConcurrentHashMap<>();
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (!level.isClientSide()) {
                String tree = com.slimefun.fabric.CultivationTrees.treeOfLeaf(SlimefunBlocks.idAt(level, pos));
                if (tree != null) {
                    cltLeafRolls.put(pos.getX() + ";" + pos.getY() + ";" + pos.getZ(),
                            level.getRandom().nextFloat() < 0.2f ? tree : "no");
                }
            }
            return true;
        });
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level.isClientSide()) {
                return;
            }
            String tree = cltLeafRolls.remove(pos.getX() + ";" + pos.getY() + ";" + pos.getZ());
            if (tree != null && !tree.equals("no")) {
                net.minecraft.world.level.block.Block.popResource(level, pos, SlimefunItems.stack(tree));
            }
        });
        new HotbarPetMechanics().onInitialize();
        new HudMechanics().onInitialize();
        new SlimeChemMechanics().onInitialize();
        new VillagerUtilMechanics().onInitialize();
        GalactifunWorld.register();
        GalactifunStargate.register();
        SlimyTreeTapsMechanics.register();
        new InfinityExpansionMechanics().onInitialize();
        new InfinityQuarryMechanics().onInitialize();
        new LitexUUCrafter().onInitialize();
        new DynaTechTickers().onInitialize();
        new InfinityStorageMechanics().onInitialize();
        new InfinityMobSimMechanics().onInitialize();
        SupremeMechanics.register();
        new SupremeGearMechanics().onInitialize();
        new CrystamaeHistoriaMagic().onInitialize();
        SfcalcMechanics.register();
        CoreOreChunkMechanics.register();
        new ExtraHeadsMechanics().onInitialize();
        new FoxyDome().onInitialize();
        new FoxyChunk().onInitialize();
        new FoxyAltar().onInitialize();
        Warfare.init();
        Warfare.register();
        PowerSuitMechanics.register();
        new FoxyMachinesMechanics().onInitialize();
        Tinker.init();
        Tinker.register();
        StorageMechanics.register();
        new ColoredEnderChestsMechanics().onInitialize();
        new PrivateStorageMechanics().onInitialize();
        new ExoticTrees().onInitialize();
        new FluffyMachinesMechanics().onInitialize();
        new ExtraToolsMechanics().onInitialize();
        new TranscendenceMechanics().onInitialize();
        new TranscendenceMachines().onInitialize();
        com.slimefun.fabric.crafting.SpecialMachines.register();
        new AlchimiaVitaeMechanics().onInitialize();
        new DynaTechMechanics().onInitialize();
        new GalactifunMechanics().onInitialize();
        GalactifunSpace.register();
        new com.slimefun.fabric.addons.ClayTechMechanics().onInitialize();
        new com.slimefun.fabric.addons.ClayTechRockets().onInitialize();
        new PotionExpansionMechanics().onInitialize();
        new CrystamaeHistoriaMechanics().onInitialize();
        new CrystamaeMachines().onInitialize();
        new SoundMufflerMechanics().onInitialize();
        new NetworksMechanics().onInitialize();
        new WarfareMachines().onInitialize();
        new FoxyChunkForceLoader().onInitialize();
        new FoxyMobsEntities().onInitialize();
        new SupremeGearAbilities().onInitialize();
        new SupremeMobTechCards().onInitialize();
        new ExoticGardenPlants().onInitialize();
        AncientAltar.register();
        Runes.register();
        Talismans.register();
        Consumables.register();
        com.slimefun.fabric.item.Gadgets.register();
        com.slimefun.fabric.item.ArmorEffects.register();
        com.slimefun.fabric.item.Radiation.register();
        BasicMachines.register();
        com.slimefun.fabric.cargo.CargoNet.register();
        com.slimefun.fabric.crafting.Miners.register();
        com.slimefun.fabric.gps.Gps.register();
        MiscItems.register();
        com.slimefun.fabric.androids.Androids.register();
        com.slimefun.fabric.electric.AutoCrafters.register();
        SlimefunBlocks.register();
        SoulboundKeep.register();
        PortableCrafter.register();
        Behaviors.register();
        com.slimefun.fabric.item.Tools.register();
        SlimefunCommands.register();
        ServerLifecycleEvents.SERVER_STARTED.register(
                server -> {
                    SlimefunItems.registryAccess = server.registryAccess();
                    // one-shot showcase map generation: -Dslimefun.showcase=true on a
                    // fresh flat world builds the exhibition platform at spawn; the
                    // marker block prevents rebuilds on later starts
                    if (Boolean.getBoolean("slimefun.showcase")
                            && server.getClass().getSimpleName().contains("GameTest") == false
                            && !Boolean.getBoolean("slimefun.gametest")) {
                        var ov = server.overworld();
                        BlockPos marker = new BlockPos(0, 63, 0);
                        if (!ov.getBlockState(marker).is(net.minecraft.world.level.block.Blocks.BEDROCK)) {
                            ShowcaseBuilder.build(ov);
                            ov.setBlockAndUpdate(marker, net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState());
                        }
                    }
                    if (server.getClass().getSimpleName().equals("GameTestServer") || Boolean.getBoolean("slimefun.gametest")) {
                        // test harness only: natural mob spawning counts scale with entity
                        // accumulation across parallel test structures and starve the tick
                        // loop (LocalMobCapCalculator hot loop) — tests spawn entities explicitly
                        var rules = server.getGameRules();
                        // jstack shows NaturalSpawner.createState/LocalMobCapCalculator
                        // saturating the server thread for the entire run — the mobcap
                        // scan is O(entities x players) per tick and natural spawns
                        // replenish what the cull removes. summon spells add entities
                        // directly, which this gamerule does not gate; the earlier
                        // regression attribution was the mock-player cull bug instead.
                        // world is reused across builds to skip regeneration: wipe all
                        // slimefun block/machine data once at startup so orphaned machines
                        // from previous runs never tick (physical blocks stay but are inert)
                        SlimefunStorage.get(server).clearBlockData();
                        // entity accumulation across reused-world runs is the dominant
                        // gate cost (jstack: arrow/projectile lifecycle churn saturated
                        // the server thread for the entire run — tens of thousands of
                        // leftover entities persisting in the reused world). the 600t
                        // culler can't catch up because processing the pile itself is
                        // the cost — wipe everything non-player once at startup.
                        for (net.minecraft.server.level.ServerLevel lvl : server.getAllLevels()) {
                            for (net.minecraft.world.entity.Entity ent : lvl.getAllEntities()) {
                                if (!(ent instanceof net.minecraft.world.entity.player.Player)) {
                                    ent.discard();
                                }
                            }
                        }
                        rules.set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, server);
                        rules.set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MONSTERS, false, server);
                        // accumulated test-structure chunks tick forever across batches;
                        // random ticks (crop/fire/ice) are the dominant per-chunk cost and
                        // no test depends on them (growth tests invoke logic directly)
                        rules.set(net.minecraft.world.level.gamerules.GameRules.RANDOM_TICK_SPEED, 0, server);
                        // entity pileup prevention: wandering test mobs repath constantly and
                        // leash/pathfinding cost explodes superlinearly with entity count.
                        // no test can outlive 600 ticks (max maxTicks is 340), so aged mobs
                        // are always leaks from finished tests.
                        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(srv -> {
                            if (srv.getTickCount() % 40 != 0) {
                                return;
                            }
                            for (net.minecraft.server.level.ServerLevel lvl : srv.getAllLevels()) {
                                int count = 0;
                                java.util.List<net.minecraft.world.entity.Entity> aged = new java.util.ArrayList<>();
                                for (net.minecraft.world.entity.Entity ent : lvl.getAllEntities()) {
                                    if (ent instanceof net.minecraft.world.entity.player.Player) {
                                        continue;
                                    }
                                    count++;
                                    if (ent.tickCount > 600) {
                                        aged.add(ent);
                                    }
                                }
                                // no count gate: anything older than 600 ticks is a
                                // guaranteed leak (no test outlives maxTicks 340) and the
                                // gate let spread-out leaks accumulate into the thousands
                                for (net.minecraft.world.entity.Entity ent : aged) {
                                    ent.discard();
                                }
                            }
                        });
                        // mock players leak out of finished tests and each one costs
                        // menu broadcasts + band/pet/ticker scans per tick — jstack
                        // samples show the aggregate saturating the server thread.
                        // a test spawns its players fresh; the longest test is maxTicks
                        // 1200 (extraheads statistical kills), so any player older than
                        // 1300 ticks is a guaranteed leak — discard unconditionally.
                        // (the earlier 500-tick threshold culled the extraheads test's
                        // player mid-run, hanging its batch forever — the build starvation)
                        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(srv -> {
                            if (srv.getTickCount() % 20 != 0) {
                                return;
                            }
                            for (net.minecraft.server.level.ServerPlayer pl
                                    : new java.util.ArrayList<>(srv.getPlayerList().getPlayers())) {
                                if (pl.tickCount > 1300) {
                                    // no closeContainer: the player is removed anyway and
                                    // transferState on big machine menus was showing up in
                                    // jstack samples as a measurable cost. discard() alone
                                    // leaves the mock in ServerPlayerList, so use the real
                                    // removal path rather than only dropping the entity.
                                    pl.getInventory().clearContent();
                                    srv.getPlayerList().remove(pl);
                                }
                            }
                        });

                    }
                });
        new SimpleMaterialGeneratorsMechanics().onInitialize();
        new com.slimefun.fabric.horizons.Megastructures().onInitialize();
        new com.slimefun.fabric.horizons.Rigs().onInitialize();
        new com.slimefun.fabric.horizons.FxTimeline().onInitialize();
        new com.slimefun.fabric.still.StillPath().onInitialize();
        LOGGER.info(
                "Slimetech New Horizons initialized: {} items, {} recipes, {} machines, {} researches",
                SlimefunItems.count(),
                SlimefunRecipes.count(),
                Machines.all().size(),
                SlimefunData.researches.size());
    }

    public static boolean isGuideBook(net.minecraft.world.item.ItemStack stack) {
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBooleanOr("slimefun_guide", false);
    }

    /** The Horizons Field Guide book — right-clicking it opens the guide menu. */
    public static net.minecraft.world.item.ItemStack guideBook() {
        var book = new net.minecraft.world.item.ItemStack(
                net.minecraft.world.item.Items.BOOK);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putBoolean("slimefun_guide", true);
        book.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(tag));
        book.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.literal("Horizons Field Guide")
                        .withStyle(net.minecraft.network.chat.Style.EMPTY
                                .withColor(0x50E2CA).withItalic(false)));
        book.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(java.util.List.of(
                        net.minecraft.network.chat.Component.literal(
                                "Right-click to open")
                                .withStyle(net.minecraft.network.chat.Style.EMPTY
                                        .withColor(0x8A95A8).withItalic(false)),
                        net.minecraft.network.chat.Component.literal(
                                "Trace a craft from ore to orbit")
                                .withStyle(net.minecraft.network.chat.Style.EMPTY
                                        .withColor(0xD5A35E).withItalic(false)))));
        book.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
                new net.minecraft.world.item.component.CustomModelData(
                        java.util.List.of(2300001.0f), java.util.List.of(),
                        java.util.List.of(), java.util.List.of()));
        book.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return book;
    }
}
