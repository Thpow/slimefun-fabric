package com.slimefun.fabric;

import com.google.gson.JsonObject;
import com.slimefun.fabric.item.Gadgets;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Implements FoxyMachines' verified item mechanics from its addon data.
 *
 * <p>Electric Wind Staff (existing): charged dash capped to the upstream
 * speed.
 *
 * <p>Electric Fire Staff / II (upstream tools/ElectricFireStaff[II]): a
 * charged blaze rod that launches a SmallFireball (cost 0.75 J, cap 100 J)
 * or a LargeFireball (cost 1.5 J, cap 200 J). Charge uses the shared gadget
 * system ({@link Gadgets#removeCharge}); capacities live in
 * {@code electric.gadgets} in this addon's JSON. Upstream multiplies the
 * projectile velocity x50 — the port bounds the fireball power for server
 * sanity (see {@code speed} in each item's {@code foxy_mechanics}).
 *
 * <p>Healing Bow (upstream weapons/HealingBow): arrows fired from a healing
 * bow are tagged; on hit the damage is cancelled, the arrow is removed, and
 * the target gets Instant Health with amplifier {@code floor(damage/5)}
 * (upstream BowShootHandler semantics).
 *
 * <p>Acri Arcum (upstream listeners/BowListener): arrows are sped up x2 and
 * glow; on hit the victim takes small armor-bypassing damage and is blinded
 * for 21 ticks (amplifier 10). Deviation: upstream scales arrow damage by
 * 0.9 before armor — that part is not reproducible through ALLOW_DAMAGE, so
 * the hit applies full arrow damage plus the post-armor bypass share.
 *
 * <p>Berry Bush Trimmer (upstream tools/BerryBushTrimmer +
 * listeners/BerryBushListener): right-clicking a sweet berry bush with the
 * shears marks it trimmed (+4 durability wear); trimmed bushes deal no
 * contact damage, breaking a bush un-trims it, and the trimmer can't shear
 * sheep. The trimmed set is persisted in machine state under
 * {@code "foxymachines;trimmed"}.
 *
 * <p>All uses are gated by the {@code foxymachines} addon toggle,
 * {@code /sf ban_item}, and the item's research. {@link SlimefunMod}
 * invokes this initializer directly.
 */
public final class FoxyMachinesMechanics implements ModInitializer {

    private static final String WIND_STAFF_ID = "ELECTRIC_WIND_STAFF";
    private static final String MECHANIC_KEY = "foxy_mechanics";
    private static final double MAX_LAUNCH_SPEED = 4.0;
    private static final double MAX_FIREBALL_SPEED = 4.0;

    private static final String HEAL_TAG = "foxymachines:healing_bow";
    private static final String ACRI_TAG = "foxymachines:acri_arcum";
    private static final String HEALING_BOW = "HEALING_BOW";
    private static final String ACRI_ARCUM = "ACRI_ARCUM";
    private static final String TRIMMER = "BERRY_BUSH_TRIMMER";
    private static final String TRIMMED_KEY = "foxymachines;trimmed";

    private record FireballCfg(boolean large, float cost, double speed) {}

    private static final String GHOST_PREFIX = "GHOST_BLOCK_";
    private static final String GHOST_REMOVER = "GHOST_BLOCK_REMOVER";
    private static final String GHOST_TAG = "slimefun_ghost_block";
    private static double launchSpeed = MAX_LAUNCH_SPEED;
    private static float windCost = 0.75F;
    private static final Map<String, FireballCfg> FIREBALLS = new HashMap<>();

    @Override
    public void onInitialize() {
        loadSettings();
        FoxyWands.register();
        FoxyField.register();
        FoxyCombat.register();
        UseItemCallback.EVENT.register(FoxyMachinesMechanics::onUseItem);
        UseBlockCallback.EVENT.register(FoxyMachinesMechanics::onUseBlock);
        UseEntityCallback.EVENT.register(FoxyMachinesMechanics::onUseEntity);
        ServerEntityEvents.ENTITY_LOAD.register(FoxyMachinesMechanics::onEntityLoad);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(FoxyMachinesMechanics::allowDamage);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(FoxyMachinesMechanics::afterDamage);
        PlayerBlockBreakEvents.AFTER.register(FoxyMachinesMechanics::afterBreak);
    }

    // ---------------- item use (staffs) ----------------

    private static InteractionResult onUseItem(
            Player player, net.minecraft.world.level.Level level,
            net.minecraft.world.InteractionHand hand) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(held);
        if (id == null || !enabled(serverPlayer, id)) {
            return InteractionResult.PASS;
        }

        if (WIND_STAFF_ID.equals(id)) {
            return windStaff(serverPlayer, held);
        }
        FireballCfg cfg = FIREBALLS.get(id);
        if (cfg != null) {
            return fireStaff(serverPlayer, held, cfg);
        }
        return InteractionResult.PASS;
    }

    static boolean enabled(ServerPlayer player, String sfId) {
        return Addons.isEnabled("foxymachines")
                && !SlimefunItems.disabledFor(player.level().getServer(), sfId)
                && Researches.isUnlocked(player, sfId);
    }

    private static InteractionResult windStaff(ServerPlayer serverPlayer, ItemStack staff) {
        if (!Gadgets.removeCharge(staff, windCost)) {
            return InteractionResult.FAIL;
        }

        Vec3 launch = serverPlayer.getLookAngle().normalize().scale(launchSpeed);
        serverPlayer.setDeltaMovement(launch);
        serverPlayer.fallDistance = 0;
        serverPlayer.connection.send(
                new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(serverPlayer));
        serverPlayer.level().playSound(
                null,
                serverPlayer.blockPosition(),
                net.minecraft.sounds.SoundEvents.TNT_PRIMED,
                net.minecraft.sounds.SoundSource.PLAYERS,
                1.0F,
                1.0F);
        serverPlayer.level().sendParticles(
                net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                serverPlayer.getX(),
                serverPlayer.getY(),
                serverPlayer.getZ(),
                8,
                0.2,
                0.2,
                0.2,
                0.01);
        return InteractionResult.CONSUME;
    }

    /**
     * Upstream: {@code p.launchProjectile(SmallFireball.class)} /
     * {@code LargeFireball.class} with velocity x50. The port bounds the
     * fireball power (per-tick acceleration) to keep the shot sane.
     */
    private static InteractionResult fireStaff(
            ServerPlayer player, ItemStack staff, FireballCfg cfg) {
        if (!Gadgets.removeCharge(staff, cfg.cost())) {
            return InteractionResult.FAIL;
        }
        Vec3 dir = player.getLookAngle().normalize();
        Vec3 power = dir.scale(cfg.speed());
        ServerLevel level = (ServerLevel) player.level();
        var ball = cfg.large()
                ? new LargeFireball(level, player, power, 1)
                : new SmallFireball(level, player, power);
        level.addFreshEntity(ball);
        level.playSound(null, player.blockPosition(),
                net.minecraft.sounds.SoundEvents.BLAZE_SHOOT,
                net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
        return InteractionResult.CONSUME;
    }

    // ---------------- bows ----------------

    /** Tags arrows fired while holding a special FoxyMachines bow. */
    private static void onEntityLoad(Entity entity, ServerLevel level) {
        if (!(entity instanceof AbstractArrow arrow)
                || !(arrow.getOwner() instanceof Player player)
                || !Addons.isEnabled("foxymachines")) {
            return;
        }
        String bow = SlimefunItems.idOf(player.getMainHandItem());
        if (bow == null) {
            bow = SlimefunItems.idOf(player.getOffhandItem());
        }
        if (HEALING_BOW.equals(bow) && Researches.isUnlocked(player, HEALING_BOW)) {
            arrow.addTag(HEAL_TAG);
        } else if (ACRI_ARCUM.equals(bow) && Researches.isUnlocked(player, ACRI_ARCUM)) {
            // Upstream BowListener.onShoot: velocity x2 + glowing.
            arrow.setDeltaMovement(arrow.getDeltaMovement().scale(2));
            arrow.setGlowingTag(true);
            arrow.addTag(ACRI_TAG);
        }
    }

    private static boolean allowDamage(
            LivingEntity entity, DamageSource source, float damageAmount) {
        // Trimmed bushes deal no contact damage (BerryBushListener).
        if (source.is(DamageTypes.SWEET_BERRY_BUSH) && Addons.isEnabled("foxymachines")) {
            Vec3 pos = source.getSourcePosition();
            if (pos != null && isTrimmed(entity.level(), BlockPos.containing(pos))) {
                return false;
            }
            return true;
        }

        // Healing Bow: cancel arrow damage, heal the hit entity instead.
        if (source.getDirectEntity() instanceof AbstractArrow arrow
                && arrow.entityTags().contains(HEAL_TAG)
                && Addons.isEnabled("foxymachines")) {
            int amplifier = Math.max(0, (int) Math.floor(damageAmount / 5.0));
            entity.addEffect(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, amplifier));
            if (entity.level() instanceof ServerLevel level) {
                level.sendParticles(
                        net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                        entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(),
                        6, 0.3, 0.3, 0.3, 0.0);
            }
            arrow.discard(); // upstream removes the arrow
            return false;
        }
        return true;
    }

    /** Acri Arcum post-hit: blindness + armor-bypass share (BowListener.onHit). */
    private static void afterDamage(
            LivingEntity entity, DamageSource source,
            float baseDamage, float damageTaken, boolean blocked) {
        if (!(source.getDirectEntity() instanceof AbstractArrow arrow)
                || !arrow.entityTags().contains(ACRI_TAG)
                || !Addons.isEnabled("foxymachines")
                || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        entity.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 21, 10, false, false));
        float bypass = (baseDamage - damageTaken) * 0.045f;
        if (bypass > 0) {
            entity.hurtServer(level,
                    level.damageSources().indirectMagic(entity, arrow.getOwner()), bypass);
        }
    }

    // ---------------- berry bush trimmer ----------------

    private static InteractionResult onUseBlock(
            Player player, net.minecraft.world.level.Level level,
            net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        String heldId = SlimefunItems.idOf(player.getItemInHand(hand));
        if (heldId != null && heldId.startsWith(GHOST_PREFIX) && !heldId.equals(GHOST_REMOVER)) {
            return level.isClientSide() || !(player instanceof ServerPlayer ghostPlayer)
                    ? InteractionResult.PASS : placeGhostBlock(ghostPlayer, hand, hit, heldId);
        }
        if (level.isClientSide()
                || !(player instanceof ServerPlayer serverPlayer)
                || !level.getBlockState(hit.getBlockPos()).is(Blocks.SWEET_BERRY_BUSH)
                || !TRIMMER.equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
            return InteractionResult.PASS;
        }
        if (!enabled(serverPlayer, TRIMMER)) {
            return InteractionResult.FAIL;
        }

        if (trim(level, hit.getBlockPos())) {
            // Upstream: +4 durability wear on the shears.
            player.getItemInHand(hand).hurtAndBreak(
                    4, serverPlayer, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        } else {
            serverPlayer.sendSystemMessage(net.minecraft.network.chat.Component
                    .literal("This berry bush is already trimmed!")
                    .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
        }
        return InteractionResult.FAIL; // upstream always cancels the use
    }

    private static InteractionResult onUseEntity(
            Player player, net.minecraft.world.level.Level level,
            net.minecraft.world.InteractionHand hand, Entity entity,
            net.minecraft.world.phys.EntityHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer
                && entity.entityTags().contains(GHOST_TAG)
                && GHOST_REMOVER.equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
            if (enabled(serverPlayer, GHOST_REMOVER)) {
                removeGhostBlock(serverPlayer.level(), entity);
            }
            return InteractionResult.SUCCESS;
        }
        // Upstream BerryBushListener: the trimmer cannot shear sheep.
        if (!level.isClientSide()
                && Addons.isEnabled("foxymachines")
                && entity instanceof net.minecraft.world.entity.animal.sheep.Sheep
                && TRIMMER.equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }

    // ---------------- ghost blocks ----------------

    private static InteractionResult placeGhostBlock(ServerPlayer player,
            net.minecraft.world.InteractionHand hand, BlockHitResult hit, String id) {
        ServerLevel level = player.level();
        ItemStack held = player.getItemInHand(hand);
        BlockPos target = hit.getBlockPos().relative(hit.getDirection());
        if (!enabled(player, id)
                || !level.mayInteract(player, target)
                || !player.mayUseItemAt(target, hit.getDirection(), held)
                || !level.getEntities((Entity) null, new net.minecraft.world.phys.AABB(target).deflate(0.49),
                        e -> true).isEmpty()) {
            return InteractionResult.FAIL;
        }
        net.minecraft.world.level.block.state.BlockState state =
                ((net.minecraft.world.item.BlockItem) held.getItem()).getBlock().defaultBlockState();
        net.minecraft.nbt.CompoundTag display = new net.minecraft.nbt.CompoundTag();
        display.store("block_state", net.minecraft.world.level.block.state.BlockState.CODEC, state);
        spawnGhostPart(level, id, EntityTypes.BLOCK_DISPLAY, target.getX(), target.getY(), target.getZ(), display);
        net.minecraft.nbt.CompoundTag hitbox = new net.minecraft.nbt.CompoundTag();
        hitbox.putFloat("width", 1.0F);
        hitbox.putFloat("height", 1.0F);
        spawnGhostPart(level, id, EntityTypes.INTERACTION,
                target.getX() + 0.5, target.getY(), target.getZ() + 0.5, hitbox);
        held.shrink(1);
        return InteractionResult.FAIL;
    }

    private static void spawnGhostPart(ServerLevel level, String id,
            net.minecraft.world.entity.EntityType<?> type,
            double x, double y, double z, net.minecraft.nbt.CompoundTag data) {
        Entity part = type.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        part.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
        part.setPos(x, y, z);
        part.addTag(GHOST_TAG);
        part.addTag(id);
        level.addFreshEntity(part);
    }

    /** Both parts carry the item id as a tag, so either one identifies the block. */
    private static void removeGhostBlock(ServerLevel level, Entity clicked) {
        String id = clicked.entityTags().stream()
                .filter(tag -> tag.startsWith(GHOST_PREFIX)).findFirst().orElse(null);
        if (id == null) {
            return;
        }
        BlockPos pos = clicked.blockPosition();
        for (Entity part : level.getEntities((Entity) null,
                new net.minecraft.world.phys.AABB(pos).inflate(0.01),
                e -> e.entityTags().contains(GHOST_TAG) && e.blockPosition().equals(pos))) {
            part.discard();
        }
        net.minecraft.world.level.block.Block.popResource(level, pos, SlimefunItems.stack(id));
    }

    private static void afterBreak(
            net.minecraft.world.level.Level level, Player player, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        // Upstream BerryBushListener.onBushBreak: trimmed state is dropped.
        if (!level.isClientSide() && state.is(Blocks.SWEET_BERRY_BUSH)) {
            untrim(level, pos);
        }
    }

    /** Trimmed positions persist as boolean keys in one machine-state tag. */
    private static net.minecraft.nbt.CompoundTag trimmedState(net.minecraft.world.level.Level level) {
        return SlimefunStorage.get(level.getServer()).machineState(TRIMMED_KEY);
    }

    private static String trimmedKey(net.minecraft.world.level.Level level, BlockPos pos) {
        return "p;" + level.dimension().identifier() + ";"
                + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static boolean isTrimmed(net.minecraft.world.level.Level level, BlockPos pos) {
        return trimmedState(level).getBooleanOr(trimmedKey(level, pos), false);
    }

    private static boolean trim(net.minecraft.world.level.Level level, BlockPos pos) {
        var state = trimmedState(level);
        String key = trimmedKey(level, pos);
        if (state.getBooleanOr(key, false)) {
            return false;
        }
        state.putBoolean(key, true);
        SlimefunStorage.get(level.getServer()).touchMachines();
        return true;
    }

    private static void untrim(net.minecraft.world.level.Level level, BlockPos pos) {
        var state = trimmedState(level);
        if (state.remove(trimmedKey(level, pos)) != null) {
            SlimefunStorage.get(level.getServer()).touchMachines();
        }
    }

    // ---------------- settings ----------------

    private void loadSettings() {
        try (var in = FoxyMachinesMechanics.class
                .getResourceAsStream("/slimefun/addons/foxymachines.json")) {
            if (in == null) {
                SlimefunMod.LOGGER.warn("FoxyMachines mechanics data was not found.");
                return;
            }

            JsonObject root = com.google.gson.JsonParser.parseReader(
                            new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
            JsonObject items = root.getAsJsonObject("items");
            for (var entry : items.entrySet()) {
                JsonObject item = entry.getValue().getAsJsonObject();
                if (!item.has(MECHANIC_KEY)) {
                    continue;
                }
                JsonObject settings = item.getAsJsonObject(MECHANIC_KEY);
                String action = settings.has("action") ? settings.get("action").getAsString() : "";
                switch (action) {
                    case "wind_launch" -> {
                        launchSpeed = Math.min(
                                MAX_LAUNCH_SPEED,
                                Math.max(0.0, settings.get("launch_speed").getAsDouble()));
                        windCost = Math.max(0.0F, settings.get("energy_cost").getAsFloat());
                    }
                    case "fireball" -> {
                        boolean large = "large".equals(
                                settings.has("projectile")
                                        ? settings.get("projectile").getAsString() : "small");
                        double speed = Math.min(MAX_FIREBALL_SPEED,
                                Math.max(0.0, settings.has("speed")
                                        ? settings.get("speed").getAsDouble() : 2.0));
                        float cost = Math.max(0.0F, settings.get("energy_cost").getAsFloat());
                        FIREBALLS.put(entry.getKey(), new FireballCfg(large, cost, speed));
                    }
                    default -> {
                    }
                }
            }
        } catch (java.io.IOException | IllegalStateException exception) {
            SlimefunMod.LOGGER.warn("Failed to load FoxyMachines mechanics data.", exception);
        }
    }
}
