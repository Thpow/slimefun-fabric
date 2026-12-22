package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;

/**
 * Limited source-backed TranscEndence behavior for Daxis: consume once for a
 * permanent-until-death effect, then clear the effect and refund stable blocks
 * on death.
 *
 * <p>Daxi effect descriptors are stored in {@code transcendence.json}. This
 * class must be registered as a Fabric main entrypoint to activate its hooks.
 */
public final class TranscendenceMechanics implements ModInitializer {

    private static final String STATE_PREFIX = "transcendence:daxis:";
    private static final String STABLE_BLOCK = "STABLEBLOCK";
    private static final int EFFECT_DURATION = Integer.MAX_VALUE;
    private static final int DEATH_REFUND_PER_DAXI = 8;

    private record Daxi(String effect, int level) {}

    private static final Map<String, Daxi> DAXIS = new HashMap<>();

    @Override
    public void onInitialize() {
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            loadDaxis();
            ItemStack held = player.getItemInHand(hand);
            String id = SlimefunItems.idOf(held);
            Daxi daxi = id == null ? null : DAXIS.get(id);
            if (daxi == null) {
                return InteractionResult.PASS;
            }

            var state = state(serverPlayer);
            if (state.getBooleanOr(id, false)) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "You already have this Daxi effect."));
                return InteractionResult.CONSUME;
            }
            if (!applyEffect(serverPlayer, daxi)) {
                return InteractionResult.PASS;
            }
            state.putBoolean(id, true);
            SlimefunStorage.get(serverPlayer.level().getServer()).touchMachines();
            held.shrink(1);
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You feel power flowing through your veins."));
            return InteractionResult.CONSUME;
        });

        // upstream StableTask: carrying an unstable ingot in survival deletes the
        // items and kills the player in a fake explosion (checked every second).
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0) {
                return;
            }
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
                    continue;
                }
                boolean unstable = false;
                var inv = player.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    ItemStack stack = inv.getItem(i);
                    String id = SlimefunItems.idOf(stack);
                    if (id != null && id.startsWith("UNSTABLEINGOT")) {
                        stack.setCount(0);
                        unstable = true;
                    }
                }
                if (unstable) {
                    player.level().explode(null, player.getX(), player.getY(), player.getZ(), 0f,
                            net.minecraft.world.level.Level.ExplosionInteraction.NONE);
                    player.setHealth(0);
                }
            }
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            loadDaxis();
            ServerPlayer player = handler.getPlayer();
            var state = state(player);
            for (Map.Entry<String, Daxi> entry : DAXIS.entrySet()) {
                if (state.getBooleanOr(entry.getKey(), false)) {
                    applyEffect(player, entry.getValue());
                }
            }
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof ServerPlayer player)) {
                return;
            }
            loadDaxis();
            var state = state(player);
            int active = 0;
            for (String id : DAXIS.keySet()) {
                if (state.getBooleanOr(id, false)) {
                    active++;
                    state.remove(id);
                }
            }
            if (active == 0) {
                return;
            }

            SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
            storage.touchMachines();
            ItemStack refund = SlimefunItems.stack(STABLE_BLOCK, active * DEATH_REFUND_PER_DAXI);
            if (!player.getInventory().add(refund)) {
                player.drop(refund, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        });
    }

    private static void loadDaxis() {
        DAXIS.clear();
        for (Map.Entry<String, JsonElement> entry : SlimefunData.items.entrySet()) {
            JsonObject item = entry.getValue().getAsJsonObject();
            if (!item.has("daxi_effect") || !item.get("daxi_effect").isJsonObject()) {
                continue;
            }
            JsonObject effect = item.getAsJsonObject("daxi_effect");
            DAXIS.put(entry.getKey(), new Daxi(
                    effect.get("effect").getAsString(),
                    effect.get("level").getAsInt()));
        }
    }

    private static net.minecraft.nbt.CompoundTag state(ServerPlayer player) {
        return SlimefunStorage.get(player.level().getServer())
                .machineState(STATE_PREFIX + player.getUUID());
    }

    private static boolean applyEffect(ServerPlayer player, Daxi daxi) {
        var key = Identifier.withDefaultNamespace(daxi.effect());
        var effect = BuiltInRegistries.MOB_EFFECT.get(key);
        if (effect.isEmpty()) {
            return false;
        }
        return player.addEffect(new MobEffectInstance(effect.get(), EFFECT_DURATION, daxi.level()));
    }
}
