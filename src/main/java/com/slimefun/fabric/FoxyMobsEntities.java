package com.slimefun.fabric;

import com.slimefun.fabric.mixin.AbstractArrowAccessor;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;

/** Vanilla-client compositions for FoxyMachines custom mobs and boss drops. */
public final class FoxyMobsEntities implements ModInitializer {
    private static final String TAG = "foxymachines:mob/";
    private static final Map<ServerLevel, Map<Mob, MobState>> ACTIVE = new HashMap<>();
    private static final Map<ServerLevel, ArrayDeque<LightningStrike>> STRIKES = new HashMap<>();
    private static final Map<LivingEntity, Float> PRE_HIT_HEALTH = new WeakHashMap<>();

    enum Pattern { CHARGE, LIGHTNING, SHOOT, SUMMON, IDLE }

    private static final class MobState {
        private Pattern pattern;
        private final ServerBossEvent bar;

        private MobState(Pattern pattern, ServerBossEvent bar) {
            this.pattern = pattern;
            this.bar = bar;
        }
    }

    private record LightningStrike(long dueTick, Player target, Vec3 position) {}

    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(FoxyMobsEntities::allowDamage);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(FoxyMobsEntities::afterDamage);
        ServerLivingEntityEvents.AFTER_DEATH.register(FoxyMobsEntities::onDeath);
        ServerEntityEvents.ENTITY_LOAD.register(FoxyMobsEntities::track);
        ServerEntityEvents.ENTITY_UNLOAD.register(FoxyMobsEntities::untrack);
        ServerTickEvents.END_LEVEL_TICK.register(FoxyMobsEntities::tickWorld);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (var mobs : ACTIVE.values()) {
                for (var state : mobs.values()) closeBar(state);
            }
            ACTIVE.clear();
            STRIKES.clear();
            PRE_HIT_HEALTH.clear();
        });
        UseItemCallback.EVENT.register((player, level, hand) -> player instanceof ServerPlayer p
                ? useEgg(p, hand) : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> player instanceof ServerPlayer p
                ? useEgg(p, hand) : InteractionResult.PASS);
    }

    private static InteractionResult useEgg(ServerPlayer player, InteractionHand hand) {
        if (player.isSpectator()) return InteractionResult.PASS;
        var egg = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(egg);
        if (!"PIXIE_QUEEN_SPAWN_EGG".equals(id) && !"HEADLESS_HORSEMAN_SPAWN_EGG".equals(id)) {
            return InteractionResult.PASS;
        }
        var level = player.level();
        if (!FoxyMachinesMechanics.enabled(player, id) || !level.mayInteract(player, player.blockPosition())) {
            return InteractionResult.FAIL;
        }
        String boss = id.substring(0, id.length() - "_SPAWN_EGG".length());
        if (spawn(level, boss, player.getX(), player.getY(), player.getZ()) == null) {
            return InteractionResult.FAIL;
        }
        egg.consume(1, player);
        return InteractionResult.SUCCESS_SERVER;
    }

    public static LivingEntity spawn(ServerLevel level, String id, double x, double y, double z) {
        EntityType<? extends LivingEntity> type = switch (id) {
            case "PIXIE", "PIXIE_QUEEN" -> net.minecraft.world.entity.EntityTypes.VEX;
            case "HELLDOG" -> net.minecraft.world.entity.EntityTypes.WOLF;
            case "HEADLESS_HORSEMAN" -> net.minecraft.world.entity.EntityTypes.SKELETON;
            case "SKELETON_HORSE" -> net.minecraft.world.entity.EntityTypes.SKELETON_HORSE;
            default -> null;
        };
        if (type == null) return null;
        LivingEntity entity = type.create(level, EntitySpawnReason.COMMAND);
        if (entity == null) return null;
        entity.setPos(x, y, z);
        double health = switch (id) {
            case "PIXIE" -> 5;
            case "PIXIE_QUEEN" -> 800;
            case "HELLDOG" -> 30;
            case "SKELETON_HORSE" -> 132;
            default -> 1;
        };
        if (entity instanceof Mob mob) {
            var maxHealth = mob.getAttribute(Attributes.MAX_HEALTH);
            if (maxHealth != null) maxHealth.setBaseValue(health);
            mob.setHealth((float) health);
            if (id.equals("PIXIE_QUEEN") || id.equals("HEADLESS_HORSEMAN") || id.equals("SKELETON_HORSE")) {
                mob.setPersistenceRequired();
            }
        }
        String name = switch (id) {
            case "PIXIE" -> "Pixie";
            case "PIXIE_QUEEN" -> "Pixie Queen";
            case "HELLDOG" -> "Helldog";
            case "HEADLESS_HORSEMAN" -> "Headless Horseman";
            default -> "";
        };
        if (!name.isEmpty()) {
            entity.setCustomName(net.minecraft.network.chat.Component.literal(name));
            entity.setCustomNameVisible(true);
        }
        if (entity instanceof Vex vex) {
            var damage = vex.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
            if (damage != null) damage.setBaseValue(id.equals("PIXIE_QUEEN") ? 28 : 24);
            if (id.equals("PIXIE_QUEEN")) vex.setGlowingTag(true);
        } else if (entity instanceof Wolf wolf) {
            wolf.startPersistentAngerTimer();
            wolf.setPersistentAngerEndTime(Long.MAX_VALUE);
            wolf.igniteForTicks(1_000_000);
            wolf.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 1, false, false));
            var damage = wolf.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
            if (damage != null) damage.setBaseValue(26);
        } else if (entity instanceof Skeleton skeleton && id.equals("HEADLESS_HORSEMAN")) {
            skeleton.setInvisible(true);
            skeleton.setItemSlot(EquipmentSlot.FEET, new ItemStack(net.minecraft.world.item.Items.NETHERITE_BOOTS));
            skeleton.setItemSlot(EquipmentSlot.LEGS, new ItemStack(net.minecraft.world.item.Items.NETHERITE_LEGGINGS));
            skeleton.setItemSlot(EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE));
            skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.CARVED_PUMPKIN));
            for (var slot : new EquipmentSlot[] {EquipmentSlot.FEET, EquipmentSlot.LEGS,
                    EquipmentSlot.CHEST, EquipmentSlot.HEAD}) skeleton.setDropChance(slot, 0);
            var damage = skeleton.getAttribute(Attributes.ATTACK_DAMAGE);
            if (damage != null) damage.setBaseValue(28);
        } else if (id.equals("SKELETON_HORSE")) {
            var armor = entity.getAttribute(Attributes.ARMOR);
            if (armor != null) armor.setBaseValue(30);
            entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.RESISTANCE, -1, 4, false, false));
        }
        entity.addTag(TAG + id);
        if (!level.addFreshEntity(entity)) return null;
        if (id.equals("HEADLESS_HORSEMAN")) {
            var horse = spawn(level, "SKELETON_HORSE", x, y, z);
            if (horse != null) entity.startRiding(horse, true, false);
        }
        track(entity, level);
        updateBarProgress(entity);
        return entity;
    }

    private static boolean tagged(Entity entity, String id) {
        return entity != null && entity.entityTags().contains(TAG + id);
    }

    private static void track(Entity entity, ServerLevel level) {
        if (!(entity instanceof Mob mob) || !mob.isAlive() || !Addons.isEnabled("foxymachines")) return;
        boolean queen = mob instanceof Vex && tagged(mob, "PIXIE_QUEEN");
        boolean horseman = mob instanceof Skeleton && tagged(mob, "HEADLESS_HORSEMAN");
        if (!queen && !horseman && !(mob instanceof Wolf && tagged(mob, "HELLDOG"))) return;
        var mobs = ACTIVE.computeIfAbsent(level, key -> new HashMap<>());
        if (mobs.containsKey(mob)) return;
        ServerBossEvent bar = null;
        if (queen || horseman) {
            bar = new ServerBossEvent(UUID.randomUUID(), Component.literal(queen ? "Pixie Queen" : "Headless Horseman"),
                    queen ? BossBarColor.GREEN : BossBarColor.RED, BossBarOverlay.PROGRESS);
            bar.setPlayBossMusic(true);
        }
        mobs.put(mob, new MobState(queen ? Pattern.CHARGE : Pattern.LIGHTNING, bar));
        if (bar != null) {
            updateBarProgress(mob);
            updateBarPlayers(level, mob, bar);
        }
    }

    private static void untrack(Entity entity, ServerLevel level) {
        var mobs = ACTIVE.get(level);
        if (mobs == null) return;
        closeBar(mobs.remove(entity));
        if (mobs.isEmpty()) ACTIVE.remove(level);
    }

    private static void closeBar(MobState state) {
        if (state == null || state.bar == null) return;
        state.bar.setVisible(false);
        state.bar.removeAllPlayers();
    }

    private static MobState state(LivingEntity mob) {
        return ACTIVE.getOrDefault(mob.level(), Map.of()).get(mob);
    }

    static ServerBossEvent bossBar(LivingEntity mob) {
        var state = state(mob);
        return state == null ? null : state.bar;
    }

    private static void updateBarProgress(LivingEntity boss) {
        var bar = bossBar(boss);
        if (bar == null) return;
        float health = boss.getHealth();
        float maxHealth = boss.getMaxHealth();
        if (tagged(boss, "HEADLESS_HORSEMAN") && boss.getVehicle() instanceof LivingEntity mount) {
            health += mount.getHealth();
            maxHealth += mount.getMaxHealth();
        }
        bar.setProgress(Mth.clamp(health / maxHealth, 0f, 1f));
    }

    private static void updateBarPlayers(ServerLevel level, Mob boss, ServerBossEvent bar) {
        for (var player : List.copyOf(bar.getPlayers())) {
            if (!level.players().contains(player) || player.distanceToSqr(boss) > 900) bar.removePlayer(player);
        }
        for (var player : level.players()) {
            if (player.distanceToSqr(boss) <= 900) bar.addPlayer(player);
        }
    }

    private static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
        if (!Addons.isEnabled("foxymachines")) return true;
        if (bypassFraction(source.getEntity()) > 0) PRE_HIT_HEALTH.put(entity, entity.getHealth());
        else PRE_HIT_HEALTH.remove(entity);
        boolean explosion = source.is(DamageTypes.EXPLOSION) || source.is(DamageTypes.PLAYER_EXPLOSION);
        if (tagged(entity, "SKELETON_HORSE")) {
            return !explosion && !source.is(DamageTypes.CRAMMING)
                    && !(source.is(DamageTypes.MAGIC) && entity.hasEffect(MobEffects.POISON));
        }
        boolean horseman = tagged(entity, "HEADLESS_HORSEMAN");
        if (!horseman && !tagged(entity, "PIXIE_QUEEN")) return true;
        if (explosion || source.is(DamageTypes.THORNS)) return false;
        return !horseman || !entity.isPassenger()
                || source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD);
    }

    private static void afterDamage(LivingEntity entity, DamageSource source, float baseDamage, float damageTaken,
                                    boolean blocked) {
        if (!Addons.isEnabled("foxymachines")) return;
        Float before = PRE_HIT_HEALTH.remove(entity);
        float fraction = bypassFraction(source.getEntity());
        // Fabric reports damageTaken before armor; compare against actual health lost.
        if (!blocked && damageTaken > 0 && fraction > 0 && before != null) {
            bypassArmor(entity, (baseDamage - (before - entity.getHealth())) * fraction);
        }
        updateBarProgress(entity);
        if (tagged(entity, "SKELETON_HORSE")) {
            for (var passenger : entity.getPassengers()) {
                if (passenger instanceof LivingEntity rider && tagged(rider, "HEADLESS_HORSEMAN")) {
                    updateBarProgress(rider);
                }
            }
        }
    }

    private static float bypassFraction(Entity attacker) {
        if (tagged(attacker, "PIXIE_QUEEN") || tagged(attacker, "HEADLESS_HORSEMAN")) return 0.12f;
        return tagged(attacker, "PIXIE") || tagged(attacker, "HELLDOG") ? 0.20f : 0f;
    }

    private static void bypassArmor(LivingEntity entity, float damage) {
        if (!(damage > 0) || !entity.isAlive()) return;
        float absorbed = Math.min(damage, entity.getAbsorptionAmount());
        entity.setAbsorptionAmount(entity.getAbsorptionAmount() - absorbed);
        float remaining = damage - absorbed;
        if (remaining < entity.getHealth()) {
            entity.setHealth(entity.getHealth() - remaining);
        } else if (entity.level() instanceof ServerLevel level) {
            entity.setHealth(0.01f);
            entity.setInvulnerableTime(0);
            entity.damageCooldownTime = 0;
            entity.hurtServer(level, level.damageSources().magic(), 100f);
        }
    }

    private static void tickWorld(ServerLevel level) {
        if (!Addons.isEnabled("foxymachines")) return;
        var strikes = STRIKES.get(level);
        if (strikes != null) {
            while (!strikes.isEmpty() && strikes.peek().dueTick() <= level.getGameTime()) {
                strike(level, strikes.remove());
            }
            if (strikes.isEmpty()) STRIKES.remove(level);
        }
        var mobs = ACTIVE.get(level);
        if (mobs == null) return;
        int tick = Math.floorMod(level.getGameTime() - 1, 100) + 1;
        for (var mob : List.copyOf(mobs.keySet())) tickMob(mob, tick);
    }

    static void setPattern(Mob mob, Pattern pattern) {
        state(mob).pattern = pattern;
    }

    static void tickMob(Mob mob, int tick) {
        if (!mob.isAlive() || !(mob.level() instanceof ServerLevel level)) return;
        var state = state(mob);
        if (state == null) return;
        if (mob instanceof Wolf dog) {
            tickHelldog(level, dog, tick);
            return;
        }
        if (tick == 100) {
            updateBarPlayers(level, mob, state.bar);
            updateBarProgress(mob);
            state.pattern = nextPattern(level, mob);
        }
        if (mob instanceof Vex queen) tickQueen(level, queen, tick, state.pattern);
        else if (mob instanceof Skeleton horseman) tickHorseman(level, horseman, tick, state.pattern);
    }

    private static Pattern nextPattern(ServerLevel level, Mob mob) {
        int roll = level.getRandom().nextInt(7);
        if (mob instanceof Vex) {
            if (roll < 2) return Pattern.CHARGE;
            if (roll < 4) {
                mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 100));
                return Pattern.SHOOT;
            }
            return roll < 6 ? Pattern.SUMMON : Pattern.IDLE;
        }
        if (roll < 2) return Pattern.LIGHTNING;
        if (roll < 5) {
            if (mob.getVehicle() instanceof LivingEntity mount) {
                mount.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 100));
            }
            return Pattern.SHOOT;
        }
        return Pattern.SUMMON;
    }

    private static List<ServerPlayer> survivalPlayers(ServerLevel level, Mob mob, double xz, double y) {
        return level.players().stream().filter(p -> p.isAlive() && p.gameMode() == GameType.SURVIVAL
                && Math.abs(p.getX() - mob.getX()) <= xz && Math.abs(p.getY() - mob.getY()) <= y
                && Math.abs(p.getZ() - mob.getZ()) <= xz).toList();
    }

    private static ServerPlayer nearestSurvival(ServerLevel level, Mob mob, double xz, double y) {
        return survivalPlayers(level, mob, xz, y).stream()
                .min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
    }

    private static void tickQueen(ServerLevel level, Vex queen, int tick, Pattern pattern) {
        switch (pattern) {
            case SUMMON -> {
                if (tick == 25) summon(level, queen, true);
            }
            case CHARGE -> {
                if (tick % 10 == 0) {
                    for (var player : survivalPlayers(level, queen, 1.6, 1.6)) queen.doHurtTarget(level, player);
                }
                queen.setIsCharging(false);
                var target = nearestSurvival(level, queen, 10, 10);
                queen.setTarget(target);
                if (target != null && (tick + 2) % 3 == 0) {
                    var direction = target.position().subtract(queen.position());
                    if (direction.lengthSqr() > 0) queen.setDeltaMovement(direction.normalize().scale(0.32));
                }
            }
            case SHOOT -> {
                queen.setIsCharging(false);
                if (tick % 5 == 0 && queen.getTarget() != null) shoot(level, queen, queen.getTarget(), true);
            }
            default -> {}
        }
    }

    private static void tickHorseman(ServerLevel level, Skeleton horseman, int tick, Pattern pattern) {
        if ((tick + 4) % 5 == 0) horseman.setTarget(nearestSurvival(level, horseman, 30, 20));
        if (pattern == Pattern.SUMMON && tick == 25) {
            summon(level, horseman, false);
        } else if (horseman.getTarget() instanceof Player player) {
            if (pattern == Pattern.SHOOT && tick % 5 == 0) {
                shoot(level, horseman, player, false);
            } else if (pattern == Pattern.LIGHTNING && tick % 8 == 0 && player.distanceToSqr(horseman) < 26 * 26) {
                STRIKES.computeIfAbsent(level, key -> new ArrayDeque<>())
                        .add(new LightningStrike(level.getGameTime() + 4, player, player.position()));
            }
        }
    }

    private static void tickHelldog(ServerLevel level, Wolf dog, int tick) {
        dog.setRemainingFireTicks(1_000_000);
        if (tick % 20 == 0) dog.setTarget(nearestSurvival(level, dog, 16, 16));
        if (tick % 10 == 0) {
            for (var player : survivalPlayers(level, dog, 1.54, 1.54)) dog.doHurtTarget(level, player);
        }
    }

    private static void summon(ServerLevel level, Mob boss, boolean queen) {
        var random = level.getRandom();
        int count = queen ? 3 + random.nextInt(2) : 3;
        double spread = queen ? 2 : 1;
        double height = queen ? 1.2 : 0.6;
        for (int i = 0; i < count; i++) {
            spawn(level, queen ? "PIXIE" : "HELLDOG", boss.getX() + (random.nextDouble() * 2 - 1) * spread,
                    boss.getY() + (1 + random.nextDouble()) * height,
                    boss.getZ() + (random.nextDouble() * 2 - 1) * spread);
        }
        level.sendParticles(queen ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.FLAME,
                boss.getX(), boss.getY(), boss.getZ(), queen ? 10 : 20, 1.5, 1.8, 1.5, 0);
    }

    private static void shoot(ServerLevel level, Mob boss, LivingEntity target, boolean queen) {
        Vec3 direction = target.position().subtract(boss.position());
        if (direction.lengthSqr() == 0) return;
        var item = new ItemStack(Items.TIPPED_ARROW);
        item.set(DataComponents.POTION_CONTENTS,
                new PotionContents(Optional.empty(), Optional.of(queen ? 0x00ff00 : 0xff0000), List.of(), Optional.empty()));
        var arrow = new Arrow(level, boss, item, null);
        ((AbstractArrowAccessor) arrow).slimefun$setBaseDamage(queen ? 24 : 22);
        arrow.setGlowingTag(true);
        arrow.setSilent(true);
        arrow.setNoGravity(true);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        arrow.setDeltaMovement(direction.normalize().scale(queen ? 1.42 : 1.64));
        level.addFreshEntity(arrow);
    }

    private static void strike(ServerLevel level, LightningStrike strike) {
        Vec3 position = strike.position();
        var bolt = new LightningBolt(EntityTypes.LIGHTNING_BOLT, level);
        bolt.setPos(position);
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
        var player = strike.target();
        if (!player.isAlive() || player.level() != level) return;
        double dx = player.getX() - position.x;
        double dy = player.getY() - position.y;
        if (dx * dx + dy * dy < 0.72 * 0.72) {
            var source = level.damageSources().lightningBolt();
            player.hurtServer(level, source, 12.4f);
            bypassArmor(player, 1.72f);
        }
    }

    private static void onDeath(LivingEntity entity, DamageSource source) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        untrack(entity, level);
        if (!Addons.isEnabled("foxymachines")) return;
        if (tagged(entity, "PIXIE_QUEEN")) {
            reward(level, entity, "PIXIE_QUEEN_HEART", 1400, 600);
        } else if (tagged(entity, "HEADLESS_HORSEMAN")) {
            reward(level, entity, "VILE_PUMPKIN", 2000, 800);
        } else if (tagged(entity, "SKELETON_HORSE")) {
            for (var passenger : entity.getPassengers()) {
                if (tagged(passenger, "HEADLESS_HORSEMAN")) passenger.kill(level);
            }
        } else if (tagged(entity, "PIXIE") && level.getRandom().nextFloat() < 0.5f) {
            ItemStack dust = SlimefunItems.stack("PIXIE_DUST");
            if (!dust.isEmpty()) net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), dust);
        }
    }

    private static void reward(ServerLevel level, LivingEntity entity, String id, int baseXp, int range) {
        entity.spawnAtLocation(level, SlimefunItems.stack(id));
        level.addFreshEntity(new net.minecraft.world.entity.ExperienceOrb(level, entity.getX(), entity.getY(),
                entity.getZ(), baseXp + level.getRandom().nextInt(range)));
    }
}
