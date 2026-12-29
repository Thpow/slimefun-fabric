package com.slimefun.fabric.mixin;

import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gametest-only: vanilla intentionally excludes players when it clears a
 *  successful test's structure entities. Mock players therefore leak out of
 *  hundreds of passing tests, keep distant chunks entity-ticking and make every
 *  per-player server system scan a crowd. Once the test has succeeded its mock
 *  player is never part of the assertion surface, so repeat the same bounded
 *  structure sweep for players. The older age-based janitor remains as the
 *  failure/timeout fallback. */
@Mixin(GameTestInfo.class)
public abstract class GametestPlayerCleanupMixin {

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
