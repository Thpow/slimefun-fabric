package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/**
 * PotionExpansion sight effects: after a sight potion is consumed, send the
 * drinker dust-particle paths to matching ore blocks in the configured cube.
 * Particle packets are sent only to that server player; no block state or
 * client rendering is changed.
 *
 * <p>The source addon keeps sight effects in memory, refreshes them once per
 * second, replaces an existing effect of the same type, and clears them on
 * milk. The bundled upstream config defaults are 120 seconds and radius 10.
 */
public final class PotionExpansionMechanics implements ModInitializer {

    private record Sight(List<Block> ores, int color) {}

    private static final class UseAttempt {
        private final String sightId;
        private final boolean milk;
        private final net.minecraft.world.InteractionHand hand;
        private final ItemStack stack;
        private final int initialCount;
        private boolean beganUsing;
        private int ticks;

        private UseAttempt(String sightId, boolean milk,
                net.minecraft.world.InteractionHand hand, ItemStack stack) {
            this.sightId = sightId;
            this.milk = milk;
            this.hand = hand;
            this.stack = stack;
            this.initialCount = stack.getCount();
        }
    }

    private static final int DEFAULT_RADIUS = 10;
    private static final int DEFAULT_DURATION_SECONDS = 120;
    private static final int MAX_VEIN_BLOCKS = 30;
    private static final double PARTICLE_SPACING = 0.3;
    private static final int VANILLA_DRINK_TICKS = 32;
    private static final Map<String, Sight> SIGHTS = new HashMap<>();
    private static final Map<UUID, Map<String, Long>> ACTIVE = new HashMap<>();
    private static final Map<UUID, UseAttempt> USES = new HashMap<>();

    private static int radius = DEFAULT_RADIUS;
    private static int durationTicks = DEFAULT_DURATION_SECONDS * 20;

    @Override
    public void onInitialize() {
        loadDefinitions();
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            ItemStack stack = player.getItemInHand(hand);
            String itemId = SlimefunItems.idOf(stack);
            boolean milk = stack.is(Items.MILK_BUCKET);
            if (!milk && (itemId == null || !SIGHTS.containsKey(itemId))) {
                return InteractionResult.PASS;
            }
            // Wait for vanilla's drink to finish so cancelled use does not
            // grant a sight effect. The actual stack is tracked through the
            // glass-bottle replacement performed by vanilla.
            USES.put(serverPlayer.getUUID(),
                    new UseAttempt(milk ? null : itemId, milk, hand, stack));
            return InteractionResult.PASS;
        });
        ServerTickEvents.END_SERVER_TICK.register(PotionExpansionMechanics::tick);
    }

    private static void loadDefinitions() {
        SIGHTS.clear();
        try (var stream = PotionExpansionMechanics.class.getResourceAsStream(
                "/slimefun/addons/potionexpansion.json")) {
            if (stream == null) {
                SlimefunMod.LOGGER.warn("PotionExpansion sight definitions are missing.");
                return;
            }
            JsonObject root = com.google.gson.JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            radius = root.has("sight_radius")
                    ? Math.max(1, root.get("sight_radius").getAsInt()) : DEFAULT_RADIUS;
            int seconds = root.has("sight_duration_seconds")
                    ? Math.max(1, root.get("sight_duration_seconds").getAsInt())
                    : DEFAULT_DURATION_SECONDS;
            durationTicks = seconds * 20;

            JsonObject items = root.getAsJsonObject("items");
            for (Map.Entry<String, JsonElement> entry : items.entrySet()) {
                JsonObject item = entry.getValue().getAsJsonObject();
                if (!item.has("sight_ores") || !item.has("sight_color")) {
                    continue;
                }
                List<Block> ores = new ArrayList<>();
                for (JsonElement oreId : item.getAsJsonArray("sight_ores")) {
                    Block block = BuiltInRegistries.BLOCK.getValue(
                            Identifier.withDefaultNamespace(oreId.getAsString()));
                    if (block != null) {
                        ores.add(block);
                    }
                }
                if (!ores.isEmpty()) {
                    SIGHTS.put(entry.getKey(),
                            new Sight(List.copyOf(ores), item.get("sight_color").getAsInt()));
                }
            }
        } catch (Exception exception) {
            SlimefunMod.LOGGER.warn("Failed to load PotionExpansion sight definitions.", exception);
        }
    }

    private static void tick(MinecraftServer server) {
        int tick = server.getTickCount();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            finishUse(player);
        }
        USES.keySet().removeIf(uuid -> server.getPlayerList().getPlayer(uuid) == null);
        if (tick % 20 != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Map<String, Long> effects = ACTIVE.get(player.getUUID());
            if (effects == null) {
                continue;
            }
            effects.entrySet().removeIf(entry -> entry.getValue() <= tick);
            if (effects.isEmpty()) {
                ACTIVE.remove(player.getUUID());
                continue;
            }
            for (String sightId : effects.keySet()) {
                Sight sight = SIGHTS.get(sightId);
                if (sight != null && player.level() instanceof ServerLevel level) {
                    showPaths(level, player, sight);
                }
            }
        }
    }

    private static void finishUse(ServerPlayer player) {
        UseAttempt attempt = USES.get(player.getUUID());
        if (attempt == null) {
            return;
        }
        attempt.ticks++;
        if (player.isUsingItem() && player.getUsedItemHand() == attempt.hand) {
            attempt.beganUsing = true;
            return;
        }
        if (!attempt.beganUsing) {
            // UseItemCallback runs before vanilla starts the use animation.
            // Discard denied/non-started uses promptly so a later drink cannot
            // accidentally complete this attempt.
            if (attempt.ticks > 2) {
                USES.remove(player.getUUID());
            }
            return;
        }
        boolean consumed = attempt.stack.getCount() < attempt.initialCount
                || (player.getAbilities().instabuild && attempt.ticks >= VANILLA_DRINK_TICKS);
        USES.remove(player.getUUID());
        if (!consumed) {
            return;
        }
        if (attempt.milk) {
            ACTIVE.remove(player.getUUID());
        } else {
            ACTIVE.computeIfAbsent(player.getUUID(), ignored -> new HashMap<>())
                    .put(attempt.sightId, (long) player.level().getServer().getTickCount() + durationTicks);
        }
    }

    private static void showPaths(ServerLevel level, ServerPlayer player, Sight sight) {
        BlockPos origin = player.blockPosition();
        Set<BlockPos> visitedVein = new HashSet<>();
        for (Block ore : sight.ores()) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        BlockPos pos = origin.offset(dx, dy, dz);
                        if (!level.getBlockState(pos).is(ore) || !visitedVein.add(pos)) {
                            continue;
                        }
                        drawPath(level, player, pos, sight.color());
                        visitedVein.addAll(findVein(level, pos, ore));
                    }
                }
            }
        }
    }

    /**
     * PotionExpansion uses Dough's {@code Vein.find(block, 30)} to avoid
     * drawing duplicate paths for neighboring blocks in the same ore vein.
     * Dough follows the six orthogonal and four horizontal diagonal neighbors.
     */
    private static Set<BlockPos> findVein(ServerLevel level, BlockPos start, Block ore) {
        Set<BlockPos> vein = new HashSet<>();
        expandVein(level, start, ore, vein);
        return vein;
    }

    private static void expandVein(
            ServerLevel level, BlockPos current, Block ore, Set<BlockPos> vein) {
        if (vein.size() >= MAX_VEIN_BLOCKS
                || !level.getBlockState(current).is(ore)
                || !vein.add(current)) {
            return;
        }
        int[][] neighbors = {
            {0, 1, 0}, {0, -1, 0}, {0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {-1, 0, 0},
            {1, 0, -1}, {-1, 0, -1}, {1, 0, 1}, {-1, 0, 1}
        };
        for (int[] offset : neighbors) {
            expandVein(level, current.offset(offset[0], offset[1], offset[2]), ore, vein);
        }
    }

    private static void drawPath(ServerLevel level, ServerPlayer player, BlockPos ore, int color) {
        double startX = player.getX();
        double startY = player.getY() + 1.0;
        double startZ = player.getZ();
        double endX = ore.getX() + 0.5;
        double endY = ore.getY() + 0.5;
        double endZ = ore.getZ() + 0.5;
        double dx = endX - startX;
        double dy = endY - startY;
        double dz = endZ - startZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance == 0) {
            return;
        }
        double stepX = dx / distance * PARTICLE_SPACING;
        double stepY = dy / distance * PARTICLE_SPACING;
        double stepZ = dz / distance * PARTICLE_SPACING;
        DustParticleOptions particle = new DustParticleOptions(color, 1.0F);
        for (double length = 0; length < distance; length += PARTICLE_SPACING) {
            player.connection.send(new ClientboundLevelParticlesPacket(
                    particle, false, false,
                    startX + stepX * (length / PARTICLE_SPACING),
                    startY + stepY * (length / PARTICLE_SPACING),
                    startZ + stepZ * (length / PARTICLE_SPACING),
                    0.0F, 0.0F, 0.0F, 0.0F, 1));
        }
    }
}
