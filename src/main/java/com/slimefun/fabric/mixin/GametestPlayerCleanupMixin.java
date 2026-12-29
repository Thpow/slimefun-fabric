package com.slimefun.fabric.mixin;

import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gametest-only: vanilla intentionally excludes players when it clears a
 *  successful test's structure entities, and it never resets placed blocks in
 *  the shared test world. Mock players therefore leak out of hundreds of
 *  passing tests, while completed machine fixtures keep their SlimefunStorage
 *  registrations and continue through every global machine ticker as if they
 *  were production builds. Once a test is finished neither is part of the
 *  assertion surface, so remove both inside the same bounded structure sweep.
 *  The older age-based player janitor remains as the timeout fallback. */
@Mixin(GameTestInfo.class)
public abstract class GametestPlayerCleanupMixin {

    @Inject(method = "finish", at = @At("RETURN"))
    private void slimefun$clearFinishedTestBlockArtifacts(CallbackInfo ci) {
        if (!Boolean.getBoolean("slimefun.gametest")) {
            return;
        }
        GameTestInfo info = (GameTestInfo) (Object) this;
        var level = info.getLevel();
        var storage = com.slimefun.fabric.SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        var bounds = info.getStructureBounds();
        int minX = (int) Math.floor(bounds.minX);
        int minY = (int) Math.floor(bounds.minY);
        int minZ = (int) Math.floor(bounds.minZ);
        int maxX = (int) Math.ceil(bounds.maxX) - 1;
        int maxY = (int) Math.ceil(bounds.maxY) - 1;
        int maxZ = (int) Math.ceil(bounds.maxZ) - 1;
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                for (String key : storage.keysInChunk(dim, cx, cz)) {
                    String[] parts = key.split(";");
                    if (parts.length != 4) {
                        continue;
                    }
                    int x = Integer.parseInt(parts[1]);
                    int y = Integer.parseInt(parts[2]);
                    int z = Integer.parseInt(parts[3]);
                    if (x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ) {
                        storage.clearPlacedBlockArtifacts(key);
                    }
                }
            }
        }
    }

    @Inject(method = "succeed", at = @At("RETURN"))
    private void slimefun$discardSuccessfulTestPlayers(CallbackInfo ci) {
        if (!Boolean.getBoolean("slimefun.gametest")) {
            return;
        }
        GameTestInfo info = (GameTestInfo) (Object) this;
        var bounds = info.getStructureBounds().inflate(1.0);
        for (Player player : info.getLevel().getEntitiesOfClass(Player.class, bounds)) {
            player.getInventory().clearContent();
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                // discard() removes the entity from the world but leaves the mock in
                // ServerPlayerList, where broadcasts, menus and per-player systems keep
                // scanning it forever. Use the real disconnect path; playerdata and
                // advancement disk saves are separately disabled in the gametest mixins.
                info.getLevel().getServer().getPlayerList().remove(serverPlayer);
            } else {
                player.discard();
            }
        }
    }
}
