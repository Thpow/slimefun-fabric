package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * Behavioral tests for the siddhi visual switches in the path menu. Every
 * test drives the real production path — the chest menu and its click
 * actions, the Listen tick, the cloud-step session — proving that a switch
 * suppresses presentation only: the state persists in the {@code siddhi}
 * compound, the underlying passive or ability keeps working, re-enabling
 * restores the visual, and one keeper's switch never touches another's.
 */
public final class StillVisualsGameTest {

    private static ServerPlayer survivalPlayer(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "still-mock"), false);
        var player = new net.minecraft.server.level.ServerPlayer(
                server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(
                net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static BlockPos floor(GameTestHelper helper, int x, int y, int z) {
        for (int dx = 0; dx < 5; dx++) {
            for (int dz = 0; dz < 5; dz++) {
                helper.setBlock(new BlockPos(x + dx, y, z + dz), Blocks.STONE);
            }
        }
        return helper.absolutePos(new BlockPos(x, y, z));
    }

    private static void standOn(ServerPlayer player, BlockPos floorAbs) {
        player.setPos(floorAbs.getX() + 2.5, floorAbs.getY() + 1.0, floorAbs.getZ() + 2.5);
    }

    private static void stepOff(ServerPlayer player, BlockPos floorAbs) {
        player.setPos(floorAbs.getX() + 2.5, floorAbs.getY() + 1.0, floorAbs.getZ() - 1.5);
    }

    private static void poll(GameTestHelper helper, int times) {
        for (int i = 0; i < times; i++) {
            StillCloudStep.poll(helper.getLevel().getServer());
        }
    }

    private static void rank(SlimefunStorage storage, ServerPlayer player, int rank) {
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", rank));
    }

    /** Slot of the switch item for one visual in the open path menu, or -1. */
    private static int switchSlot(ServerPlayer player, String label) {
        var container = player.containerMenu;
        if (!(container instanceof com.slimefun.fabric.guide.GuideMenu menu)) {
            return -1;
        }
        for (int i = 0; i < menu.getContainer().getContainerSize(); i++) {
            var name = menu.getContainer().getItem(i).get(DataComponents.CUSTOM_NAME);
            if (name != null && name.getString().contains(label)) {
                return i;
            }
        }
        return -1;
    }

    private static void click(ServerPlayer player, int slot) {
        player.containerMenu.clicked(slot, 0, ContainerInput.PICKUP, player);
    }

    private static void cleanup(GameTestHelper helper, ServerPlayer... players) {
        var server = helper.getLevel().getServer();
        for (ServerPlayer player : players) {
            StillCloudStep.drop(player.getUUID());
            if (server.getPlayerList().getPlayer(player.getUUID()) != null) {
                server.getPlayerList().remove(player);
            }
        }
    }

    /** The path menu shows one switch per siddhi visual, and clicking the
     *  cloud-step switch persists "hidden" into the siddhi compound. */
    @GameTest(maxTicks = 60)
    public void pathMenuExposesVisualSwitches(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        try {
            StillMenu.open(player);
            for (StillVisuals.Visual visual : StillVisuals.Visual.values()) {
                if (switchSlot(player, visual.label()) < 0) {
                    helper.fail("the path menu must expose a switch for " + visual.label());
                    return;
                }
            }
            int cloudSlot = switchSlot(player, StillVisuals.Visual.CLOUD.label());
            click(player, cloudSlot);
            if (StillVisuals.on(storage, player.getUUID(), StillVisuals.Visual.CLOUD)) {
                helper.fail("clicking the switch must persist hidden state");
                return;
            }
            if (!storage.still(player.getUUID()).getCompoundOrEmpty("siddhi").contains("cloud")) {
                helper.fail("the switch must live in the player's siddhi state");
                return;
            }
            click(player, switchSlot(player, StillVisuals.Visual.CLOUD.label()));
            if (!StillVisuals.on(storage, player.getUUID(), StillVisuals.Visual.CLOUD)) {
                helper.fail("clicking again must show the visual");
                return;
            }
        } finally {
            cleanup(helper, player);
        }
        helper.succeed();
    }

    /** With Listen hidden the sense still answers — the same presence count —
     *  but no outline leases are taken and none are sent to the client. */
    @GameTest(maxTicks = 60)
    public void listenSwitchSuppressesOutlinesKeepsSense(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer listener = survivalPlayer(helper);
        rank(storage, listener, 1);
        var cow = helper.spawn(net.minecraft.world.entity.EntityTypes.COW, new BlockPos(2, 2, 2));
        listener.teleportTo(cow.getX() + 2.0, cow.getY(), cow.getZ());
        listener.setDeltaMovement(0.0, 0.0, 0.0);
        listener.setShiftKeyDown(true);

        try {
            StillVisuals.set(storage, listener.getUUID(), StillVisuals.Visual.LISTEN, false);
            for (int i = 0; i < 2; i++) {
                if (StillSiddhi.tickListen(listener, 1) != 0) {
                    helper.fail("Listen triggered before three still ticks");
                    return;
                }
            }
            int heard = StillSiddhi.tickListen(listener, 1);
            if (heard != 1) {
                helper.fail("hiding the outlines must not silence Listen itself, heard " + heard);
                return;
            }
            if (StillSiddhi.activeListenGlows(listener.getUUID()) != 0) {
                helper.fail("a hidden Listen must not take outline leases");
                return;
            }
            // re-showing restores the outlines on the next trigger, and hiding
            // again lifts the live leases promptly instead of fading over ten seconds
            StillVisuals.set(storage, listener.getUUID(), StillVisuals.Visual.LISTEN, true);
            listener.teleportTo(cow.getX() + 3.0, cow.getY(), cow.getZ());
            listener.setDeltaMovement(0.0, 0.0, 0.0);
            for (int i = 0; i < 3; i++) {
                StillSiddhi.tickListen(listener, 1);
            }
            if (StillSiddhi.activeListenGlows(listener.getUUID()) != 1) {
                helper.fail("re-showing Listen must restore its outlines");
                return;
            }
            StillVisuals.set(storage, listener.getUUID(), StillVisuals.Visual.LISTEN, false);
            StillVisuals.clearLive(listener, StillVisuals.Visual.LISTEN);
            if (StillSiddhi.activeListenGlows(listener.getUUID()) != 0) {
                helper.fail("hiding Listen must drop its live outline leases");
                return;
            }
        } finally {
            cleanup(helper, listener);
        }
        helper.succeed();
    }

    /** Cloud-step hidden: the foothold ghosts still carry the keeper — the
     *  ability is untouched — but no ribbons spawn; re-showing brings the
     *  ribbons back on the next step. */
    @GameTest(maxTicks = 60)
    public void cloudStepSwitchSuppressesRibbonsKeepsFootholds(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        try {
            rank(storage, player, 7);
            StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.CLOUD, false);
            BlockPos base = floor(helper, 1, 10, 1);
            standOn(player, base);
            poll(helper, 1);
            stepOff(player, base);
            poll(helper, 2);
            if (!StillCloudStep.isActive(player.getUUID())) {
                helper.fail("hiding the ribbons must never block the step itself: "
                        + StillCloudStep.debugState(player));
                return;
            }
            if (StillCloudStep.ghostCount(player.getUUID()) == 0) {
                helper.fail("the foothold ghosts are gameplay, not the switch's target");
                return;
            }
            if (StillCloudVisuals.ribbonCount(player.getUUID()) != 0) {
                helper.fail("a hidden cloud-step must not spawn shoulder ribbons");
                return;
            }
            standOn(player, base);
            poll(helper, 1);
            StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.CLOUD, true);
            stepOff(player, base);
            poll(helper, 2);
            if (!StillCloudStep.isActive(player.getUUID())) {
                helper.fail("the second step never started");
                return;
            }
            if (StillCloudVisuals.ribbonCount(player.getUUID()) != 2) {
                helper.fail("re-showing must restore the ribbon pair");
                return;
            }
        } finally {
            cleanup(helper, player);
        }
        helper.succeed();
    }

    /** One keeper's switch is private: hiding their own ribbons leaves a
     *  neighbouring keeper's pair intact. */
    @GameTest(maxTicks = 60)
    public void visualSwitchesArePerPlayer(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer hidden = survivalPlayer(helper);
        ServerPlayer shown = survivalPlayer(helper);
        try {
            rank(storage, hidden, 7);
            rank(storage, shown, 7);
            StillVisuals.set(storage, hidden.getUUID(), StillVisuals.Visual.CLOUD, false);
            BlockPos base = floor(helper, 1, 10, 1);
            standOn(hidden, base);
            standOn(shown, base);
            poll(helper, 1);
            stepOff(hidden, base);
            shown.setPos(base.getX() + 2.5, base.getY() + 1.0, base.getZ() + 6.5);
            poll(helper, 2);
            if (!StillCloudStep.isActive(hidden.getUUID()) || !StillCloudStep.isActive(shown.getUUID())) {
                helper.fail("both keepers should be stepping");
                return;
            }
            if (StillCloudVisuals.ribbonCount(hidden.getUUID()) != 0) {
                helper.fail("the hiding keeper should carry no ribbons");
                return;
            }
            if (StillCloudVisuals.ribbonCount(shown.getUUID()) != 2) {
                helper.fail("another keeper's switch must not dim this keeper's ribbons");
                return;
            }
        } finally {
            cleanup(helper, hidden, shown);
        }
        helper.succeed();
    }
}
