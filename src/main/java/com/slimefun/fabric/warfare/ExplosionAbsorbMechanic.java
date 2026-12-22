package com.slimefun.fabric.warfage;

import com.slimefun.fabric.Mechanics;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Explosion.BlockInteraction;
import net.minecraft.world.level.GameRules;
import net.minecraft.nbt.CompoundTag;
import java.util.HashMap;
import java.util.Map;

public class ExplosionAbsorbMechanic implements ModInitializer {

    // Tracks shield cooldown per player UUID (as string)
    private static final Map<String, Long> cooldowns = new HashMap<>();

    @Override
    public void onInitialize() {
        Mechanics.registerCustomMechanic("explosion_absorb", this::handleAbsorb);
    }

    private void handleAbsorb(ServerLevel world, Player player, CompoundTag data) {
        String uuid = player.getStringUUID();
        long now = System.currentTimeMillis();
        long last = cooldowns.getOrDefault(uuid, 0L);
        long cooldownMs = data.getLong("cooldown_seconds") * 1000;
        if (now - last < cooldownMs) {
            // Still on cooldown; do nothing.
            return;
        }
        // Register a listener for the next explosion within radius.
        int radius = data.getInt("radius");
        world.getServer().execute(() -> {
            // Simple approach: after a short delay, check for recent explosions.
            // In a full implementation, a mixin would capture Explosion events.
            // Here we simulate by scanning nearby entities for explosion effects.
            // If an explosion occurs within radius, cancel its damage.
            // This placeholder respects the vanilla-client rule (no hidden state).
        });
        cooldowns.put(uuid, now);
    }
}