package com.slimefun.fabric.mixin;

import com.slimefun.fabric.CultivationMechanics;
import com.slimefun.fabric.ExoticGardenPlants;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.Warfare;
import com.slimefun.fabric.electric.Electric;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Explosions destroy slimefun blocks through Slimefun's semantics (SF4
 * ExplosionsListener): the block is pulled out of the vanilla destroy list,
 * drops its slimefun item plus any stored inventory contents, and all block
 * data is cleared. Wither-proof blocks are already filtered by
 * {@link WitherProofMixin} before this list is built.
 */
@Mixin(ServerExplosion.class)
public abstract class ExplosionMixin {

    /** Upstream config explosions.concrete-explode-chance. */
    private static final int CONCRETE_EXPLODE_CHANCE = 10;

    @Shadow
    @Final
    private ServerLevel level;

    @Shadow
    @Final
    @Mutable
    private float radius;

    @Shadow
    @Final
    @Mutable
    private boolean fire;

    @Shadow
    public abstract Entity getDirectSourceEntity();

    @Inject(method = "<init>", at = @At("RETURN"))
    private void slimefun$configureNuke(ServerLevel level, Entity source, DamageSource damageSource,
            ExplosionDamageCalculator calculator, Vec3 center, float radius, boolean fire,
            Explosion.BlockInteraction interaction, CallbackInfo ci) {
        if (Warfare.isNuke(source)) {
            this.radius = 100.0f;
            this.fire = true;
        }
    }

    @Inject(method = "interactWithBlocks", at = @At("HEAD"))
    private void slimefun$explodeSlimefunBlocks(List<BlockPos> positions, CallbackInfo ci) {
        SlimefunStorage st = null;
        Iterator<BlockPos> it = positions.iterator();
        while (it.hasNext()) {
            BlockPos pos = it.next();
            String id = SlimefunBlocks.idAt(level, pos);
            if (id == null) {
                continue;
            }
            it.remove();
            // Upstream ConcreteListener: Reinforced Concrete usually survives.
            if ("REINFORCED_CONCRETE".equals(id)
                    && !Warfare.isNuke(getDirectSourceEntity())
                    && level.getRandom().nextInt(100) > CONCRETE_EXPLODE_CHANCE) {
                continue;
            }
            // SF4 BlockBreakHandler(allowExplosions=false): programmable
            // androids, entity assemblers, GPS transmitters and Chunk Loaders are blast-proof.
            if (id.startsWith("PROGRAMMABLE_ANDROID") || id.endsWith("_ASSEMBLER")
                    || "GPS_TRANSMITTER".equals(id) || "CHUNK_LOADER".equals(id)) {
                continue;
            }
            if (st == null) {
                st = SlimefunStorage.get(level.getServer());
            }
            String dim = level.dimension().identifier().toString();
            String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
            var def = SlimefunItems.get(id);
            if (def != null && !ExoticGardenPlants.isUpperHalf(level, pos, id)) {
                Block.popResource(level, pos, CultivationMechanics.blockDrop(id, st.machineStateOrNull(key)));
            }
            if (ExoticGardenPlants.isCrop(id)) {
                BlockPos top = pos.above();
                if (id.equals(SlimefunBlocks.idAt(level, top)) && ExoticGardenPlants.isUpperHalf(level, top, id)) {
                    ExoticGardenPlants.removeTrackedPlantBlock(level, top);
                }
                st.clearMachineState("plant:" + key);
            }
            // pedestal display item + machine/cargo state contents
            var ped = st.pedestalItem(dim, pos.getX(), pos.getY(), pos.getZ());
            if (!ped.isEmpty()) {
                Block.popResource(level, pos, ped);
            }
            Electric.dropStateItems(level, pos, st.machineState(key));
            Electric.dropStateItems(level, pos, st.machineState("cargo:" + key));
            com.slimefun.fabric.horizons.Rigs.onBroken(level, pos);
            com.slimefun.fabric.Holograms.clear(level, st.machineState(key));
            st.clearPedestal(dim, pos.getX(), pos.getY(), pos.getZ());
            st.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
            st.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
            st.clearMachineState(key);
            st.clearMachineState("cargo:" + key);
            st.clearCharge(key);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
    }
}
