package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Rank passives (slices 1 + 4). Personal and bounded: no items, no energy, no
 * machine throughput.
 *
 * Rank 1: hunger drains 20% slower — implemented as a 20% refund chance per
 *   shank lost, so it never creates food, only slows the drain.
 * Rank 2: +50% sneaking speed while sneaking; farmland trample protection lives
 *   in {@code mixin/StillTrampleMixin} (integrator wiring).
 * Rank 3: Tend — right-clicking a plant with an empty hand gives it one growth
 *   tick, at most 30 per server day; tending also feeds the {@code tendStreak}
 *   vow counter. Vanilla bonemealable plants get a real growth tick; ExoticGarden
 *   plants get their ripening timer advanced. Neither creates items.
 * Rank 4: hand-brewed tea buffs last 2x — applied where the ceremonial tea's
 *   effects are granted ({@link #teaDurationFactor}).
 */
public final class StillSiddhi {

    private StillSiddhi() {}

    private static final Identifier SNEAK_MOD =
            Identifier.fromNamespaceAndPath("slimefun", "still_sneak_speed");
    private static final Map<UUID, Integer> lastFood = new HashMap<>();
    private static int tick = 0;

    private static boolean eventsRegistered = false;

    /** Interaction and death-event wiring, called once from StillPath.ensureInitialized. */
    public static synchronized void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer sp)
                    || !(level instanceof net.minecraft.server.level.ServerLevel sl)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            var heldItem = player.getItemInHand(hand);
            if (!heldItem.isEmpty() || com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            return tend(sp, sl, hit.getBlockPos()) ? net.minecraft.world.InteractionResult.SUCCESS
                    : net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (source.getEntity() instanceof ServerPlayer sp) {
                StillVows.onPlayerKill(sp);
            }
        });
    }

    /** The rank-4 tea multiplier: 2x buff duration for a keeper of the tea. */
    public static int teaDurationFactor(net.minecraft.world.entity.LivingEntity entity, String sfId) {
        if (!"STILL_CEREMONIAL_TEA".equals(sfId) || !(entity instanceof ServerPlayer sp)) {
            return 1;
        }
        SlimefunStorage storage = SlimefunStorage.get(sp.level().getServer());
        return StillPath.rank(storage, sp.getUUID()) >= 4 ? 2 : 1;
    }

    /**
     * Tend: one growth tick by hand, at most 30 per server day. Returns true when
     * the click tended something.
     */
    public static boolean tend(ServerPlayer player, net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.BlockPos pos) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        if (StillPath.rank(storage, player.getUUID()) < 3) {
            return false;
        }
        var state = level.getBlockState(pos);
        String sfId = com.slimefun.fabric.SlimefunBlocks.idAt(level, pos);
        boolean exoticPlant = sfId != null && (sfId.endsWith("_BUSH") || sfId.endsWith("_PLANT"));
        boolean bonemealable = state.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock bn
                && bn.isValidBonemealTarget(level, pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION);
        if (!exoticPlant && !bonemealable) {
            return false;
        }
        boolean[] allowed = {false};
        storage.stillUpdate(player.getUUID(), still -> {
            com.slimefun.fabric.still.StillBudget.rollover(still, StillPath.dayOf(level));
            int used = still.getIntOr("tendedToday", 0);
            if (used < 30) {
                still.putInt("tendedToday", used + 1);
                // the tend streak: consecutive server days with a tending action
                int day = StillPath.dayOf(level);
                int lastDay = still.getIntOr("tendDay", -1);
                if (lastDay == day - 1) {
                    still.putInt("tendStreak", still.getIntOr("tendStreak", 0) + 1);
                } else if (lastDay != day) {
                    still.putInt("tendStreak", 1);
                }
                still.putInt("tendDay", day);
                allowed[0] = true;
            }
        });
        if (!allowed[0]) {
            player.sendSystemMessage(net.minecraft.network.chat.Component
                    .literal("§8The hands are tired. Thirty tendings a day."), true);
            return true;
        }
        if (bonemealable) {
            ((net.minecraft.world.level.block.BonemealableBlock) state.getBlock())
                    .performBonemeal(level, level.getRandom(), pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION);
        } else {
            // exotic plant: advance the ripening timer by five minutes of growth
            String key = "plant:" + level.dimension().identifier() + ";"
                    + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
            var plantState = storage.machineState(key);
            if (plantState.contains("t")) {
                plantState.putLong("t", plantState.getLongOr("t", level.getGameTime()) - 6000);
                storage.touchMachines();
            }
        }
        if (!Boolean.getBoolean("slimefun.gametest")) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                    pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 3, 0.25, 0.25, 0.25, 0);
        }
        return true;
    }

    public static void tickPassives(MinecraftServer server) {
        if (++tick % 20 != 0) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            int rank = StillPath.rank(storage, player.getUUID());
            if (rank >= 1) {
                hungerPassive(player);
            }
            sneakPassive(player, rank >= 2);
        }
    }

    private static void hungerPassive(ServerPlayer player) {
        int food = player.getFoodData().getFoodLevel();
        Integer last = lastFood.put(player.getUUID(), food);
        if (last != null && food < last) {
            // refund 20% of lost shanks in expectation, never above the previous level
            int lost = last - food;
            for (int i = 0; i < lost; i++) {
                if (player.level().getRandom().nextFloat() < 0.2f) {
                    player.getFoodData().setFoodLevel(Math.min(last, food + 1));
                    break;
                }
            }
        }
    }

    private static void sneakPassive(ServerPlayer player, boolean active) {
        var attribute = player.getAttribute(Attributes.SNEAKING_SPEED);
        if (attribute == null) {
            return;
        }
        boolean present = attribute.getModifier(SNEAK_MOD) != null;
        boolean want = active && player.isShiftKeyDown();
        if (want && !present) {
            attribute.addTransientModifier(new AttributeModifier(SNEAK_MOD, 0.5,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        } else if (!want && present) {
            attribute.removeModifier(SNEAK_MOD);
        }
    }
}
