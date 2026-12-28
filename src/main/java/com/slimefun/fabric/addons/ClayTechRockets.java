package com.slimefun.fabric.addons;

import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.addons.ClayTechPlanets.Planet;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class ClayTechRockets implements ModInitializer {

    private static final Pattern FUEL_LORE = Pattern.compile("^Current Fuel Level: (\\d+)/(\\d+)$");
    private static final Pattern ROCKET = Pattern.compile("CT_ROCKET_\\d+");
    private static final String ROCKET_LAUNCHER = "CT_ROCKET_LAUNCHER";
    private static final String BASE_SIGNER = "CT_PLANET_BASE_SIGNER";
    private static final int FIRST_PLANET_SLOT = 12;

    private record PendingLaunch(UUID player, ServerLevel origin, BlockPos launcher,
            long launchTick, Planet target, int cost) {}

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
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, be) -> {
            if (!BASE_SIGNER.equals(SlimefunBlocks.idAt(world, pos))) return;
            var storage = SlimefunStorage.get(world.getServer());
            String dim = world.dimension().identifier().toString();
            var tag = baseTag(world.getServer());
            String owner = storage.blockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
            String key = owner + ":" + dim;
            if (pos.equals(signerAt(tag, key))) {
                tag.remove(key);
                storage.setDirty();
                if (player.getStringUUID().equals(owner)) {
                    player.sendSystemMessage(Component.literal("Planet base destroyed."));
                }
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!PENDING.isEmpty()) {
                tickCountdowns(server);
            }
        });
    }

    private static InteractionResult onUseBlock(
            net.minecraft.world.entity.player.Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!(level instanceof ServerLevel serverLevel) || hand != InteractionHand.MAIN_HAND
                || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        String id = SlimefunBlocks.idAt(level, pos);
        if (!ROCKET_LAUNCHER.equals(id)) {
            return InteractionResult.PASS;
        }
        if (SlimefunItems.disabledFor(serverLevel.getServer(), id) || !Researches.isUnlocked(player, id)) {
            return InteractionResult.FAIL;
        }
        Planet origin = ClayTechPlanets.forLevel(level);
        if (!ownsLauncher(serverPlayer, serverLevel, pos)) {
            serverPlayer.sendSystemMessage(Component.literal("You do not own this rocket launcher."));
        } else if (origin == null) {
            serverPlayer.sendSystemMessage(Component.literal("This launcher works on Earth, Celadon or Terracotta."));
        } else if (!isRocket(player.getItemInHand(hand))) {
            serverPlayer.sendSystemMessage(Component.literal("Hold a rocket to open the planet picker."));
        } else if (!PENDING.containsKey(player.getUUID())) {
            openPicker(serverPlayer, serverLevel, pos.immutable(), origin);
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean isRocket(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return id != null && ROCKET.matcher(id).matches();
    }

    private static boolean ownsLauncher(ServerPlayer player, ServerLevel level, BlockPos pos) {
        String dim = level.dimension().identifier().toString();
        return ROCKET_LAUNCHER.equals(SlimefunBlocks.idAt(level, pos))
                && player.getStringUUID().equals(SlimefunStorage.get(level.getServer())
                        .blockOwner(dim, pos.getX(), pos.getY(), pos.getZ()));
    }

    private static void openPicker(ServerPlayer player, ServerLevel level, BlockPos pos, Planet origin) {
        var planets = ClayTechPlanets.PLANETS.stream()
                .sorted(Comparator.comparingInt(origin::fuelTo)).toList();
        var buttons = new SimpleContainer(27);
        for (int i = 0; i < planets.size(); i++) {
            Planet planet = planets.get(i);
            var icon = new ItemStack(planet.icon());
            icon.set(DataComponents.CUSTOM_NAME, Component.literal(planet.name()));
            icon.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal("Distance: " + Math.abs(origin.distance() - planet.distance())),
                    Component.literal("Fuel cost: " + origin.fuelTo(planet)),
                    Component.literal("Habitable: " + (planet.habitable() ? "Yes" : "No")),
                    Component.literal("Gravity: 1/" + planet.gravityDivisor()),
                    Component.literal("Harm level: " + planet.harm()),
                    Component.literal("Cold: " + (planet.cold() ? "Yes" : "No")),
                    Component.literal(planet == origin ? "Current planet" : "Click to launch"))));
            buttons.setItem(FIRST_PLANET_SLOT + i, icon);
        }
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) ->
                new ChestMenu(MenuType.GENERIC_9x3, id, inventory, buttons, 3) {
                    @Override
                    public boolean stillValid(Player viewer) {
                        return viewer == player && player.level() == level
                                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64
                                && ownsLauncher(player, level, pos);
                    }

                    @Override
                    public void clicked(int slot, int button, ContainerInput input, Player viewer) {
                        int index = slot - FIRST_PLANET_SLOT;
                        if (input == ContainerInput.PICKUP && button == 0 && index >= 0 && index < planets.size()
                                && stillValid(viewer) && schedule(player, level, pos, origin, planets.get(index))) {
                            player.closeContainer();
                        }
                    }
                }, Component.literal("Select a destination")));
    }

    private static boolean schedule(ServerPlayer player, ServerLevel originLevel, BlockPos pos,
            Planet origin, Planet target) {
        if (PENDING.containsKey(player.getUUID())) return false;
        if (origin == target) {
            player.sendSystemMessage(Component.literal("You are already on this planet."));
            return false;
        }
        var rocket = player.getMainHandItem();
        if (!isRocket(rocket) || rocket.getCount() != 1) {
            player.sendSystemMessage(Component.literal("Hold exactly one rocket to launch."));
            return false;
        }
        int cost = origin.fuelTo(target);
        int[] fuel = fuelOf(rocket);
        if (fuel == null || fuel[0] < cost) {
            player.sendSystemMessage(Component.literal("Not enough fuel: need " + cost + ", have "
                    + (fuel == null ? 0 : fuel[0]) + "."));
            return false;
        }
        if (originLevel.getServer().getLevel(target.dimension()) == null) {
            player.sendSystemMessage(Component.literal("Target planet dimension is not loaded."));
            return false;
        }
        PENDING.put(player.getUUID(), new PendingLaunch(player.getUUID(), originLevel, pos,
                originLevel.getServer().getTickCount() + 200L, target, cost));
        COUNTDOWN.put(player.getUUID(), 10);
        player.sendSystemMessage(Component.literal("Rocket launch in 10 seconds..."));
        return true;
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
            int[] fuel = fuelOf(held);
            if (player.level() != launch.origin() || !isRocket(held)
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
        ServerLevel target = server.getLevel(launch.target().dimension());
        if (target == null) {
            player.sendSystemMessage(Component.literal("Target planet dimension is not loaded."));
            return;
        }
        BlockPos launcherPos = launch.launcher();
        if (!ownsLauncher(player, launch.origin(), launcherPos)) {
            player.sendSystemMessage(Component.literal("Launch aborted: launcher is missing."));
            return;
        }
        BlockPos feet = destination(player, target);
        if (feet == null) {
            player.sendSystemMessage(Component.literal("Launch aborted: no safe landing found."));
            return;
        }
        if (!player.teleportTo(target, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5,
                java.util.Set.of(), player.getYRot(), player.getXRot(), true)) {
            return;
        }
        var storage = SlimefunStorage.get(server);
        String origin = launch.origin().dimension().identifier().toString();
        storage.removeBlock(origin, launcherPos.getX(), launcherPos.getY(), launcherPos.getZ());
        storage.removeBlockOwner(origin, launcherPos.getX(), launcherPos.getY(), launcherPos.getZ());
        String launcherKey = Electric.posKey(origin, launcherPos);
        storage.clearMachineState(launcherKey);
        storage.clearCharge(launcherKey);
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

    private static BlockPos destination(ServerPlayer player, ServerLevel target) {
        String key = player.getUUID() + ":" + target.dimension().identifier();
        var signer = signerAt(baseTag(target.getServer()), key);
        if (signer != null && isSigner(target, signer, player)) {
            var feet = signer.above();
            if (safeStandingAt(target, feet)) {
                return target.getBlockState(feet.above(2)).isAir() ? feet.above() : feet;
            }
        }
        for (int attempt = 0; attempt < 24; attempt++) {
            int x = target.getRandom().nextInt(20000) - 10000;
            int z = target.getRandom().nextInt(20000) - 10000;
            var column = new BlockPos(x, 64, z);
            if (!target.getWorldBorder().isWithinBounds(column)) continue;
            target.getChunkAt(column);
            var feet = target.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            if (safeStandingAt(target, feet)) return feet;
        }
        return null;
    }

    private static boolean safeStandingAt(ServerLevel level, BlockPos feet) {
        if (!level.getWorldBorder().isWithinBounds(feet) || level.isOutsideBuildHeight(feet.above())
                || level.isOutsideBuildHeight(feet.below())) {
            return false;
        }
        var floor = feet.below();
        var state = level.getBlockState(floor);
        return state.isFaceSturdy(level, floor, Direction.UP) && state.getFluidState().isEmpty()
                && !state.is(Blocks.MAGMA_BLOCK) && !state.is(Blocks.CACTUS)
                && level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir();
    }

    private static net.minecraft.nbt.CompoundTag baseTag(net.minecraft.server.MinecraftServer server) {
        return SlimefunStorage.get(server).machineState("claytech-planet-bases");
    }

    private static BlockPos signerAt(net.minecraft.nbt.CompoundTag tag, String key) {
        int[] saved = tag.getIntArray(key).orElse(new int[0]);
        return saved.length == 3 ? new BlockPos(saved[0], saved[1] - 1, saved[2]) : null;
    }

    private static boolean isSigner(ServerLevel level, BlockPos pos, ServerPlayer player) {
        return level.getBlockState(pos).is(Blocks.OBSIDIAN)
                && BASE_SIGNER.equals(SlimefunBlocks.idAt(level, pos))
                && player.getStringUUID().equals(SlimefunStorage.get(level.getServer()).blockOwner(
                        level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ()));
    }

    /** Upstream PlanetBaseListener block-place: records the signer's position as the
     * player's base (one per player per planet). Called from the SlimefunBlocks place hook. */
    public static void onSignerPlaced(net.minecraft.server.level.ServerPlayer player, Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel) || ClayTechPlanets.forLevel(level) == null) {
            player.sendSystemMessage(Component.literal("Planetary bases can be signed only on a frontier world."));
            return;
        }
        var tag = baseTag(serverLevel.getServer());
        String key = player.getUUID() + ":" + level.dimension().identifier().toString();
        BlockPos previous = signerAt(tag, key);
        if (previous != null && isSigner(serverLevel, previous, player)) {
            player.sendSystemMessage(Component.literal("You already have a base on this planet."));
            return;
        }
        tag.putIntArray(key, new int[]{pos.getX(), pos.getY() + 1, pos.getZ()});
        SlimefunStorage.get(serverLevel.getServer()).setDirty();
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
