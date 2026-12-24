package com.slimefun.fabric.addons;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * ClayTech rocket travel. Upstream RocketLauncherListener: right-click the launcher
 * GUI with a fueled rocket, 10-second countdown, then teleport to the target planet
 * (player base if set, else a random safe location), consuming fuel = 25 + planet
 * distance and the launcher itself (it is re-given as an item).
 * Deviations: no chest-menu planet picker — overworld launches go to the moon,
 * launches anywhere else return to the overworld; the moon is slimefun:the_moon
 * shared with galactifun.
 */
public final class ClayTechRockets implements ModInitializer {

    private static final Pattern FUEL_LORE = Pattern.compile("^Current Fuel Level: (\\d+)/(\\d+)$");
    private static final String ROCKET_LAUNCHER = "CT_ROCKET_LAUNCHER";

    private record PendingLaunch(UUID player, ServerLevel origin, BlockPos launcher,
            long launchTick, String targetDim, int cost) {}

    private static final Map<UUID, PendingLaunch> PENDING = new HashMap<>();
    private static final Map<UUID, Integer> COUNTDOWN = new HashMap<>();

    @Override
    public void onInitialize() {
        // the launcher click must pre-empt generic machine-menu handlers: several of
        // them return FAIL for machine clicks, which halts the UseBlockCallback chain
        // before this handler runs (test-verified). register in an early phase.
        net.minecraft.resources.Identifier early = net.minecraft.resources.Identifier.fromNamespaceAndPath(
                "slimefun", "rocket_launcher_click");
        UseBlockCallback.EVENT.addPhaseOrdering(early, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(early, ClayTechRockets::onUseBlock);
        // upstream PlanetBaseListener: breaking a planet-base-signer clears the base
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> {
            if (!"CT_PLANET_BASE_SIGNER".equals(SlimefunBlocks.idAt(world, pos))) {
                return true;
            }
            var tag = baseTag(world.getServer());
            String key = player.getUUID() + ":" + world.dimension().identifier().toString();
            if (tag.contains(key)) {
                tag.remove(key);
                player.sendSystemMessage(Component.literal("Planet base destroyed."));
            }
            return true;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!PENDING.isEmpty()) {
                tickCountdowns(server);
            }
        });
    }

    private static InteractionResult onUseBlock(
            net.minecraft.world.entity.player.Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
        if (!ROCKET_LAUNCHER.equals(id)) {
            return InteractionResult.PASS;
        }
        ItemStack held = serverPlayer.getItemInHand(hand);
        String heldId = SlimefunItems.idOf(held);
        if (heldId == null || !heldId.matches("CT_ROCKET_\\d+") || held.getCount() != 1) {
            serverPlayer.sendSystemMessage(Component.literal("Hold a fueled rocket to launch."));
            return InteractionResult.SUCCESS;
        }
        int[] fuel = fuelOf(held);
        if (fuel == null) {
            serverPlayer.sendSystemMessage(Component.literal("This rocket has no fuel gauge."));
            return InteractionResult.SUCCESS;
        }
        ServerLevel serverLevel = (ServerLevel) level;
        boolean inOverworld = serverLevel.dimension() == Level.OVERWORLD;
        String targetDim = inOverworld ? "slimefun:the_moon" : "minecraft:overworld";
        // upstream fuel cost: 25 + distance; earth distance 0, moon distance 100 -> 125
        int cost = 125;
        if (fuel[0] < cost) {
            serverPlayer.sendSystemMessage(Component.literal(
                    "Not enough fuel: need " + cost + ", have " + fuel[0] + "."));
            return InteractionResult.SUCCESS;
        }
        if (PENDING.containsKey(serverPlayer.getUUID())) {
            return InteractionResult.SUCCESS;
        }
        PENDING.put(serverPlayer.getUUID(), new PendingLaunch(
                serverPlayer.getUUID(), serverLevel, hit.getBlockPos().immutable(),
                serverLevel.getServer().getTickCount() + 200L, targetDim, cost));
        COUNTDOWN.put(serverPlayer.getUUID(), 10);
        serverPlayer.sendSystemMessage(Component.literal("Rocket launch in 10 seconds..."));
        return InteractionResult.SUCCESS;
    }

    private static void tickCountdowns(net.minecraft.server.MinecraftServer server) {
        for (PendingLaunch launch : new ArrayList<>(PENDING.values())) {
            ServerPlayer player = server.getPlayerList().getPlayer(launch.player());
            if (player == null) {
                PENDING.remove(launch.player());
                COUNTDOWN.remove(launch.player());
                continue;
            }
            ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
            String heldId = SlimefunItems.idOf(held);
            int[] fuel = fuelOf(held);
            if (player.level() != launch.origin() || heldId == null || !heldId.matches("CT_ROCKET_\\d+")
                    || held.getCount() != 1 || fuel == null || fuel[0] < launch.cost()) {
                player.sendSystemMessage(Component.literal("Launch aborted: rocket no longer in hand."));
                PENDING.remove(launch.player());
                COUNTDOWN.remove(launch.player());
                continue;
            }
            long remaining = Math.ceilDiv(launch.launchTick() - server.getTickCount(), 20);
            Integer last = COUNTDOWN.get(launch.player());
            if (remaining > 0) {
                if (last == null || last != (int) remaining) {
                    COUNTDOWN.put(launch.player(), (int) remaining);
                    player.sendSystemMessage(Component.literal("Launch in " + remaining + "..."));
                }
                continue;
            }
            PENDING.remove(launch.player());
            COUNTDOWN.remove(launch.player());
            launch(player, held, launch);
        }
    }

    private static void launch(ServerPlayer player, ItemStack rocket, PendingLaunch launch) {
        var server = player.level().getServer();
        ServerLevel target = null;
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().toString().equals(launch.targetDim())) {
                target = level;
                break;
            }
        }
        if (target == null) {
            player.sendSystemMessage(Component.literal("Target planet dimension is not loaded."));
            return;
        }
        BlockPos launcherPos = launch.launcher();
        if (!ROCKET_LAUNCHER.equals(SlimefunBlocks.idAt(launch.origin(), launcherPos))) {
            player.sendSystemMessage(Component.literal("Launch aborted: launcher is missing."));
            return;
        }
        // upstream: player planet base if set, else random safe location within 10000 blocks
        BlockPos surface = null;
        var bases = baseTag(server);
        String baseKey = player.getUUID() + ":" + launch.targetDim();
        if (bases.contains(baseKey)) {
            int[] bp = bases.getIntArray(baseKey).orElse(new int[0]);
            if (bp.length == 3) {
                surface = new BlockPos(bp[0], bp[1], bp[2]);
            }
        }
        if (surface == null) {
            int x = target.getRandom().nextInt(20000) - 10000;
            int z = target.getRandom().nextInt(20000) - 10000;
            surface = target.getHeightmapPos(
                    net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 128, z));
        }
        if (!player.teleportTo(target, surface.getX() + 0.5, surface.getY() + 1, surface.getZ() + 0.5,
                java.util.Set.of(), player.getYRot(), player.getXRot(), true)) {
            return;
        }
        var storage = SlimefunStorage.get(server);
        String origin = launch.origin().dimension().identifier().toString();
        storage.removeBlock(origin, launcherPos.getX(), launcherPos.getY(), launcherPos.getZ());
        storage.removeBlockOwner(origin, launcherPos.getX(), launcherPos.getY(), launcherPos.getZ());
        storage.clearMachineState(com.slimefun.fabric.electric.Electric.posKey(origin, launcherPos));
        launch.origin().removeBlock(launcherPos, false);
        var launcherItem = SlimefunItems.stack(ROCKET_LAUNCHER);
        if (!launcherItem.isEmpty() && !player.getInventory().add(launcherItem)) {
            player.drop(launcherItem, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        // deduct fuel, rewriting the visible lore line
        int[] fuel = fuelOf(rocket);
        if (fuel != null) {
            rewriteFuel(rocket, Math.max(0, fuel[0] - launch.cost()), fuel[1]);
        }
        player.sendSystemMessage(Component.literal("Rocket arrived."));
    }


    private static net.minecraft.nbt.CompoundTag baseTag(net.minecraft.server.MinecraftServer server) {
        return com.slimefun.fabric.SlimefunStorage.get(server).machineState("claytech-planet-bases");
    }

    /** Upstream PlanetBaseListener block-place: records the signer's position as the
     * player's base (one per player per planet). Called from the SlimefunBlocks place hook. */
    public static void onSignerPlaced(net.minecraft.server.level.ServerPlayer player, Level level, BlockPos pos) {
        var tag = baseTag(player.level().getServer());
        String key = player.getUUID() + ":" + level.dimension().identifier().toString();
        if (tag.contains(key)) {
            player.sendSystemMessage(Component.literal("You already have a base on this planet."));
            return;
        }
        tag.putIntArray(key, new int[]{pos.getX(), pos.getY() + 1, pos.getZ()});
        player.sendSystemMessage(Component.literal("Planet base established."));
    }

    private static int[] fuelOf(ItemStack rocket) {
        var lore = rocket.get(DataComponents.LORE);
        if (lore == null) {
            return null;
        }
        for (var line : lore.lines()) {
            var m = FUEL_LORE.matcher(line.getString());
            if (m.matches()) {
                return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
            }
        }
        return null;
    }

    private static void rewriteFuel(ItemStack rocket, int now, int max) {
        var lore = rocket.get(DataComponents.LORE);
        List<Component> lines = new ArrayList<>();
        for (var line : lore.lines()) {
            if (FUEL_LORE.matcher(line.getString()).matches()) {
                lines.add(Component.literal("Current Fuel Level: " + now + "/" + max));
            } else {
                lines.add(line);
            }
        }
        rocket.set(DataComponents.LORE, new ItemLore(lines));
    }
}
