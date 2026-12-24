package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.effect.ServerMobEffectEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * TranscEndence Daxi activation, effect refresh and death handling.
 */
public final class TranscendenceMechanics implements ModInitializer {

    private static final String STATE_PREFIX = "transcendence:daxis:";
    private static final String TINKER_PROTECTION = "tinker";
    private static final String STABLE_BLOCK = "STABLEBLOCK";
    private static final int EFFECT_DURATION = Integer.MAX_VALUE;
    private static final int DEATH_REFUND_PER_DAXI = 8;
    private static final int REFRESH_INTERVAL = 15 * 20;
    private static final int REFRESH_THRESHOLD = 60 * 20;

    private record Daxi(Holder<MobEffect> effect, int amplifier) {
        void apply(ServerPlayer player) {
            boolean absorption = effect.equals(MobEffects.ABSORPTION);
            MobEffectInstance current = player.getEffect(effect);
            if (!absorption && current != null && current.getAmplifier() == amplifier
                    && current.getDuration() > REFRESH_THRESHOLD) {
                return;
            }
            MobEffectInstance replacement = new MobEffectInstance(effect, EFFECT_DURATION, amplifier);
            player.forceAddEffect(replacement, null);
            if (absorption && player.getEffect(effect) == replacement) {
                replacement.onEffectStarted(player);
            }
        }
    }

    private static final Map<String, Daxi> daxis = new HashMap<>();

    @Override
    public void onInitialize() {
        loadDaxis();
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            ItemStack held = player.getItemInHand(hand);
            String id = SlimefunItems.idOf(held);
            Daxi daxi = daxis.get(id);
            if (daxi == null) {
                return InteractionResult.PASS;
            }

            SlimefunStorage storage = storage(serverPlayer);
            CompoundTag state = storage.machineState(stateKey(serverPlayer));
            if (state.getBooleanOr(id, false)) {
                player.sendSystemMessage(Component.literal("You already have this Daxi effect."));
                return InteractionResult.CONSUME;
            }
            state.putBoolean(id, true);
            storage.touchMachines();
            DaxiActivation.play(serverPlayer, id);
            daxi.apply(serverPlayer);
            held.shrink(1);
            player.sendSystemMessage(Component.literal("You feel power flowing through your veins."));
            return InteractionResult.CONSUME;
        });

        Set<ServerPlayer> pendingRefresh = new HashSet<>();
        ServerMobEffectEvents.AFTER_REMOVE.register((effect, entity, context) -> {
            if (entity instanceof ServerPlayer player && player.isAlive()) {
                pendingRefresh.add(player);
            }
        });
        ServerMobEffectEvents.BEFORE_ADD.register((effect, entity, context) -> {
            if (entity instanceof ServerPlayer player && player.isAlive()
                    && daxis.values().stream().anyMatch(daxi -> daxi.effect().equals(effect.getEffect())
                            && daxi.amplifier() != effect.getAmplifier())) {
                pendingRefresh.add(player);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % REFRESH_INTERVAL == 0) {
                pendingRefresh.addAll(server.getPlayerList().getPlayers());
            }
            if (!pendingRefresh.isEmpty()) {
                var players = Set.copyOf(pendingRefresh);
                pendingRefresh.clear();
                players.forEach(this::refresh);
            }
        });

        // upstream StableTask: carrying an unstable ingot in survival deletes the
        // items and kills the player in a fake explosion (checked every second).
        ServerTickEvents.END_SERVER_TICK.register(server -> {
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

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> refresh(handler.getPlayer()));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> refresh(newPlayer));

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof ServerPlayer player)) {
                return;
            }
            pendingRefresh.remove(player);
            SlimefunStorage storage = storage(player);
            CompoundTag state = storage.machineStateOrNull(stateKey(player));
            if (state == null || state.getLongOr(TINKER_PROTECTION, 0L) >= System.currentTimeMillis()) {
                return;
            }
            int active = 0;
            for (String id : daxis.keySet()) {
                if (state.getBooleanOr(id, false)) {
                    active++;
                    state.remove(id);
                }
            }
            if (active == 0) {
                return;
            }

            storage.touchMachines();
            ItemStack refund = SlimefunItems.stack(STABLE_BLOCK, active * DEATH_REFUND_PER_DAXI);
            if (player.level().getGameRules().get(GameRules.KEEP_INVENTORY)) {
                player.getInventory().add(refund);
            }
            if (!refund.isEmpty()) {
                player.drop(refund, false, Prediction.SERVER_ONLY);
            }
        });
    }

    private void loadDaxis() {
        for (Map.Entry<String, JsonElement> entry : SlimefunData.items.entrySet()) {
            JsonObject item = entry.getValue().getAsJsonObject();
            if (!item.has("daxi_effect") || !item.get("daxi_effect").isJsonObject()) {
                continue;
            }
            JsonObject effect = item.getAsJsonObject("daxi_effect");
            var key = Identifier.withDefaultNamespace(effect.get("effect").getAsString());
            BuiltInRegistries.MOB_EFFECT.get(key).ifPresent(holder ->
                    daxis.put(entry.getKey(), new Daxi(holder, effect.get("level").getAsInt() - 1)));
        }
    }

    static void extendTinkerProtection(ServerPlayer player) {
        SlimefunStorage storage = storage(player);
        storage.machineState(stateKey(player)).putLong(TINKER_PROTECTION, System.currentTimeMillis() + 5000);
        storage.touchMachines();
    }

    private static SlimefunStorage storage(ServerPlayer player) {
        return SlimefunStorage.get(player.level().getServer());
    }

    private static String stateKey(ServerPlayer player) {
        return STATE_PREFIX + player.getUUID();
    }

    static boolean hasActiveDaxiEffect(ServerPlayer player, Holder<MobEffect> effect) {
        CompoundTag state = storage(player).machineStateOrNull(stateKey(player));
        return state != null && daxis.entrySet().stream().anyMatch(entry ->
                entry.getValue().effect().equals(effect) && state.getBooleanOr(entry.getKey(), false));
    }

    private void refresh(ServerPlayer player) {
        if (!player.isAlive() || player.isRemoved()) {
            return;
        }
        CompoundTag state = storage(player).machineStateOrNull(stateKey(player));
        if (state != null) {
            daxis.forEach((id, daxi) -> {
                if (state.getBooleanOr(id, false)) {
                    daxi.apply(player);
                }
            });
        }
    }
}
