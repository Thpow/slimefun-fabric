package com.slimefun.fabric;

import com.slimefun.fabric.crafting.RitualFx;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Upstream SacrificialAltarListener drops, re-choreographed for Slimetech New
 * Horizons: the sacrifice's soul is visibly drawn into the altar plate in a
 * converging soul-fire orbit, then rises as a helix of souls while the altar
 * answers with layered sound. Right-clicking the plate whispers a hint about
 * the sacrifice it hungers for.
 */
public final class FoxyAltar implements ModInitializer {

    private static final long HINT_COOLDOWN_TICKS = 100;
    private static final Map<String, Long> HINT_COOLDOWNS = new HashMap<>();

    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.AFTER_DEATH.register(FoxyAltar::onDeath);
        UseBlockCallback.EVENT.register(FoxyAltar::onUse);
    }

    private static void onDeath(LivingEntity entity, DamageSource source) {
        if (!Addons.isEnabled("foxymachines") || !(entity.level() instanceof ServerLevel level)
                || entity instanceof ArmorStand) return;
        BlockPos altar = findAltar(entity.blockPosition(), level);
        if (altar == null) return;
        ItemStack drop = ItemStack.EMPTY;
        var type = entity.getType();
        if (type == EntityTypes.RABBIT) drop = SlimefunItems.stack("CURSED_RABBIT_PAW");
        else if (entity instanceof Player) drop = SlimefunItems.stack("HUMAN_SKULL");
        else if (type == EntityTypes.WITHER_SKELETON && level.getRandom().nextFloat() < .75f)
            drop = SlimefunItems.stack("UNHOLY_WITHER_SKELETON_BONE");
        else if (entity instanceof Fox fox && fox.getVariant() == Fox.Variant.SNOW
                && level.getRandom().nextFloat() < .75f) drop = SlimefunItems.stack("POLAR_FOX_HIDE");
        else if (type == EntityTypes.MAGMA_CUBE && level.getRandom().nextFloat() < .5f)
            drop = SlimefunItems.stack("MAGMA_ESSENCE");
        else if (type == EntityTypes.PARROT && level.getRandom().nextFloat() < .75f)
            drop = SlimefunItems.stack("PARROT_FEATHER");
        else if (type == EntityTypes.TROPICAL_FISH && level.getRandom().nextFloat() < .75f)
            drop = SlimefunItems.stack("TROPICAL_FISH_SCALE");
        if (!drop.isEmpty()) {
            if (type != EntityTypes.RABBIT && !(entity instanceof Player)
                    && level.getRandom().nextFloat() < (type == EntityTypes.MAGMA_CUBE ? .25f : .33f)) drop.setCount(2);
            net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), drop);
        }
        if (level.getRandom().nextFloat() < .33f) {
            ItemStack blood = SlimefunItems.stack("BLOOD");
            if (!blood.isEmpty()) {
                if (level.getRandom().nextFloat() < .25f) blood.setCount(2);
                net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), blood);
            }
        }
        sacrificeFx(level, entity.position(), altar);
    }

    /**
     * Interactive hint: touching the plate with a right-click shows a faint
     * inward soul spiral and whispers what the altar wants. Cooldown per
     * altar keeps repeated clicks cheap; the cooldown map is pruned so it
     * cannot grow without bound.
     */
    private static InteractionResult onUse(
            Player player, Level level, net.minecraft.world.InteractionHand hand, BlockHitResult hitResult) {
        if (level.isClientSide() || hand != net.minecraft.world.InteractionHand.MAIN_HAND
                || !Addons.isEnabled("foxymachines") || !(level instanceof ServerLevel sl)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hitResult.getBlockPos();
        if (!"SACRIFICIAL_ALTAR_BLACKSTONE_PRESSURE_PLATE".equals(SlimefunBlocks.idAt(level, pos))) {
            return InteractionResult.PASS;
        }
        String key = level.dimension().identifier() + ";" + pos.asLong();
        long now = sl.getGameTime();
        Long last = HINT_COOLDOWNS.get(key);
        if (last != null && now - last < HINT_COOLDOWN_TICKS) {
            return InteractionResult.PASS;
        }
        HINT_COOLDOWNS.put(key, now);
        if (HINT_COOLDOWNS.size() > 256) {
            HINT_COOLDOWNS.values().removeIf(t -> now - t > HINT_COOLDOWN_TICKS * 20);
        }
        Vec3 center = Vec3.atBottomCenterOf(pos).add(0, 0.4, 0);
        RitualFx.orbit(sl, center, 1.1, 8, now * 0.3, ParticleTypes.SOUL);
        RitualFx.helix(sl, center, 0.5, 1.6, 10, now * 0.2, ParticleTypes.SOUL_FIRE_FLAME);
        RitualFx.sound(sl, pos, SoundEvents.SCULK_CATALYST_BLOOM, 0.7f, 0.8f);
        RitualFx.sound(sl, pos, SoundEvents.BEACON_AMBIENT, 0.4f, 0.6f);
        player.sendSystemMessage(Component.literal(
                "The altar hungers… slay a creature upon it to claim what its soul becomes."));
        return InteractionResult.PASS;
    }

    /**
     * Sacrifice choreography: soul-fire orbit converging from the victim onto
     * the altar plate, a rising helix of departing souls, and a layered
     * soundscape. Fixed particle counts regardless of victim or altar count.
     */
    static void sacrificeFx(ServerLevel level, Vec3 victimPos, BlockPos altar) {
        Vec3 plate = Vec3.atBottomCenterOf(altar).add(0, 0.5, 0);
        var random = level.getRandom();
        for (int i = 0; i < 16; i++) {
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    victimPos.x + random.nextDouble() * 2 - 1,
                    victimPos.y + 1.2 + random.nextDouble() * .8,
                    victimPos.z + random.nextDouble() * 2 - 1,
                    1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.SOUL, victimPos.x, victimPos.y, victimPos.z, 40, 0, 0, 0, 0);
        RitualFx.beam(level, victimPos.add(0, 1.0, 0), plate, ParticleTypes.SOUL);
        RitualFx.orbit(level, plate, 1.3, 10, level.getGameTime() * 0.4, ParticleTypes.SOUL_FIRE_FLAME);
        RitualFx.helix(level, plate, 0.7, 2.6, 14, level.getGameTime() * 0.25, ParticleTypes.SCULK_SOUL);
        RitualFx.shockwave(level, plate, 1.8, ParticleTypes.LARGE_SMOKE);
        RitualFx.sound(level, altar, SoundEvents.SCULK_CATALYST_BLOOM, 1.0f, 0.7f);
        RitualFx.sound(level, altar, SoundEvents.WITHER_AMBIENT, 0.35f, 1.4f);
        RitualFx.sound(level, altar, SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f, 0.5f);
    }

    /** Soul-fire burst used by FoxyQuests shard deaths; kept small and self-contained. */
    static void particles(ServerLevel level, Vec3 pos) {
        var random = level.getRandom();
        for (int i = 0; i < 16; i++) {
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x + random.nextDouble() * 2 - 1,
                    pos.y + 1.2 + random.nextDouble() * .8, pos.z + random.nextDouble() * 2 - 1,
                    1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.SOUL, pos.x, pos.y, pos.z, 40, 0, 0, 0, 0);
    }

    public static BlockPos findAltar(BlockPos pos, Level level) {
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            BlockPos p = pos.offset(x, y, z);
            if (level.getBlockState(p).is(Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE)
                    && "SACRIFICIAL_ALTAR_BLACKSTONE_PRESSURE_PLATE".equals(SlimefunBlocks.idAt(level, p))) return p;
        }
        return null;
    }
}
