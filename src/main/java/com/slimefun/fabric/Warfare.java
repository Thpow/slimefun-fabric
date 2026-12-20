package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.item.Gadgets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * SlimefunWarfare mechanics, data-driven by item fields:
 *   "gun":     {"damage": H, "range": R, "min_range": M,
 *               "cooldown_ticks": T, "ammo_free": true|false}
 *              Right-click fires an instant hitscan shot. Damage is in
 *              half-hearts. Consumes ONE item carrying a "bullet" field
 *              unless ammo_free.
 *   "bullet":  {"multiplier": M, "fire_seconds": S}
 *              Ammo consumed by guns; multiplies base damage and may ignite.
 *   "grenade": {"explosion_power": P, "fire": true|false,
 *               "cloud_duration": T, "cloud_radius": R,
 *               "cloud": [{"effect":"id","duration":D,"level":L}]}
 *              Chemical grenades apply their explosion and effects at impact.
 *
 * NUCLEAR_BOMB removes the clicked block and primes TNT there for five seconds.
 */
public final class Warfare {

    private record Gun(float damage, double range, double minRange,
            int cooldownTicks, boolean ammoFree, float energyCost,
            float maxCharge, boolean energyFire) {}

    private record Cloud(String effect, int duration, int level) {}

    private record Grenade(float power, boolean fire, boolean breakBlocks,
            int cloudDuration, float cloudRadius,
            List<Cloud> clouds) {}

    private record Bullet(float multiplier, float fireSeconds) {}

    private record Thrown(Snowball entity, Grenade spec, ServerLevel level) {}

    private record PendingNuke(ServerLevel level, Vec3 pos, long explodeAt) {}

    private static final Map<String, Gun> GUNS = new HashMap<>();
    private static final Map<String, Bullet> BULLETS = new HashMap<>();
    private static final Map<String, Grenade> GRENADES = new HashMap<>();
    /** "uuid|gunId" -> last shot tick. */
    private static final Map<String, Long> COOLDOWNS = new HashMap<>();
    private static final List<Thrown> FLYING = new ArrayList<>();
    private static final List<PendingNuke> NUKES = new ArrayList<>();

    private Warfare() {}

    public static void init() {
        GUNS.clear();
        BULLETS.clear();
        GRENADES.clear();
        COOLDOWNS.clear();
        FLYING.clear();
        NUKES.clear();
        for (Map.Entry<String, JsonElement> e : SlimefunData.items.entrySet()) {
            String id = e.getKey();
            JsonObject d = e.getValue().getAsJsonObject();
            if (d.has("gun")) {
                JsonObject g = d.getAsJsonObject("gun");
                GUNS.put(id, new Gun(
                        g.has("damage") ? g.get("damage").getAsFloat() : 4.0f,
                        g.has("range") ? g.get("range").getAsDouble() : 30.0,
                        g.has("min_range") ? g.get("min_range").getAsDouble() : 0.0,
                        g.has("cooldown_ticks") ? g.get("cooldown_ticks").getAsInt() : 10,
                        g.has("ammo_free") && g.get("ammo_free").getAsBoolean(),
                        g.has("energy_cost") ? g.get("energy_cost").getAsFloat() : 0,
                        g.has("max_charge") ? g.get("max_charge").getAsFloat() : 0,
                        g.has("energy_fire") && g.get("energy_fire").getAsBoolean()));
            }
            if (d.has("bullet")) {
                JsonObject b = d.getAsJsonObject("bullet");
                BULLETS.put(id, new Bullet(
                        b.has("multiplier") ? b.get("multiplier").getAsFloat() : 1.0f,
                        b.has("fire_seconds") ? b.get("fire_seconds").getAsFloat() : 0.0f));
            }
            if (d.has("grenade")) {
                JsonObject g = d.getAsJsonObject("grenade");
                List<Cloud> clouds = new ArrayList<>();
                if (g.has("cloud")) {
                    for (JsonElement ce : g.getAsJsonArray("cloud")) {
                        JsonObject c = ce.getAsJsonObject();
                        clouds.add(new Cloud(
                                c.get("effect").getAsString(),
                                c.has("duration") ? c.get("duration").getAsInt() : 200,
                                c.has("level") ? c.get("level").getAsInt() : 1));
                    }
                }
                GRENADES.put(id, new Grenade(
                        g.has("explosion_power") ? g.get("explosion_power").getAsFloat() : 2.0f,
                        g.has("fire") && g.get("fire").getAsBoolean(),
                        !g.has("break_blocks") || g.get("break_blocks").getAsBoolean(),
                        g.has("cloud_duration") ? g.get("cloud_duration").getAsInt() : 300,
                        g.has("cloud_radius") ? g.get("cloud_radius").getAsFloat() : 4.0f,
                        clouds));
            }
        }
        SlimefunMod.LOGGER.info("Warfare: {} guns, {} bullets, {} grenades",
                GUNS.size(), BULLETS.size(), GRENADES.size());
    }

    public static void register() {
        UseBlockCallback.EVENT.register(Warfare::onUseBlock);
        UseItemCallback.EVENT.register(Warfare::onUseItem);
        ServerTickEvents.END_SERVER_TICK.register(Warfare::tick);
    }

    private static InteractionResult onUseBlock(Player player, Level level,
            InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)
                || !(level instanceof ServerLevel sl) || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        String heldId = SlimefunItems.idOf(held);
        BlockPos pos = hit.getBlockPos();
        if ("NUCLEAR_BOMB".equals(heldId)) {
            level.removeBlock(pos, false);
            String dim = sl.dimension().identifier().toString();
            SlimefunStorage st = SlimefunStorage.get(level.getServer());
            st.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
            st.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
            st.clearMachineState(dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ());
            NUKES.add(new PendingNuke(sl,
                    new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5),
                    sl.getServer().getTickCount() + 100));
            return InteractionResult.SUCCESS;
        }
        if (heldId == null) {
            return InteractionResult.PASS;
        }
        Gun gun = GUNS.get(heldId);
        if (gun != null) {
            fireGun(sp, sl, held, heldId, gun);
            return InteractionResult.SUCCESS;
        }
        Grenade grenade = GRENADES.get(heldId);
        if (grenade != null) {
            throwGrenade(sp, sl, held, grenade);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult onUseItem(Player player, Level level,
            InteractionHand hand) {
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)
                || !(level instanceof ServerLevel sl) || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        String heldId = SlimefunItems.idOf(held);
        if (heldId == null) {
            return InteractionResult.PASS;
        }
        Gun gun = GUNS.get(heldId);
        if (gun != null) {
            fireGun(sp, sl, held, heldId, gun);
            return InteractionResult.SUCCESS;
        }
        Grenade grenade = GRENADES.get(heldId);
        if (grenade != null) {
            throwGrenade(sp, sl, held, grenade);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    // ---------------- guns ----------------

    private static void fireGun(ServerPlayer player, ServerLevel level,
            ItemStack held, String gunId, Gun gun) {
        long now = level.getServer().getTickCount();
        String key = player.getUUID() + "|" + gunId;
        Long last = COOLDOWNS.get(key);
        if (last != null && now - last < gun.cooldownTicks()) {
            return;
        }
        // Upstream guns prefer offhand ammo; the Energy Rifle uses stored charge.
        Bullet bullet = null;
        int ammoSlot = -1;
        if (gun.energyCost() > 0) {
            if (Gadgets.charge(held) < gun.energyCost()) {
                noAmmo(player, level);
                return;
            }
            Gadgets.setCharge(held, Gadgets.charge(held) - gun.energyCost(), gun.maxCharge());
            if (gun.energyFire()) {
                bullet = new Bullet(1.0f, 5.0f);
            }
        } else if (!gun.ammoFree()) {
            Bullet offhand = BULLETS.get(SlimefunItems.idOf(player.getOffhandItem()));
            if (offhand != null) {
                bullet = offhand;
                ammoSlot = 40;
            }
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                if (bullet != null || i == 40) {
                    continue;
                }
                ItemStack s = player.getInventory().getItem(i);
                if (s.isEmpty() || s == held) {
                    continue;
                }
                Bullet b = BULLETS.get(SlimefunItems.idOf(s));
                if (b != null) {
                    bullet = b;
                    ammoSlot = i;
                    break;
                }
            }
            if (bullet == null) {
                noAmmo(player, level);
                return;
            }
        }
        COOLDOWNS.put(key, now);
        if (ammoSlot >= 0) {
            player.getInventory().getItem(ammoSlot).shrink(1);
        }
        float damage = gun.damage() * (bullet != null ? bullet.multiplier() : 1.0f);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0f);
        Vec3 end = eye.add(look.scale(gun.range()));
        // Clip against blocks first so the beam stops at walls.
        BlockHitResult blockHit = level.clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double maxDist = blockHit.getType() == HitResult.Type.MISS
                ? gun.range() : eye.distanceTo(blockHit.getLocation());
        Vec3 capped = eye.add(look.scale(maxDist));
        // Entity scan inside the swept box; ignore entities inside min_range.
        AABB swept = player.getBoundingBox()
                .expandTowards(look.scale(maxDist)).inflate(1.0);
        LivingEntity target = null;
        double hitDist = maxDist;
        Vec3 hitPos = capped;
        for (var e : level.getEntities(player, swept,
                en -> en instanceof LivingEntity le && le.isAlive() && en != player)) {
            Optional<Vec3> clip = e.getBoundingBox().inflate(0.3).clip(eye, capped);
            if (clip.isEmpty()) {
                continue;
            }
            double d = eye.distanceTo(clip.get());
            if (d < hitDist && d >= gun.minRange()) {
                hitDist = d;
                target = (LivingEntity) e;
                hitPos = clip.get();
            }
        }
        // Trace particles along the ray so the shot is visible.
        for (double t = 1.5; t < hitDist; t += 1.5) {
            Vec3 p = eye.add(look.scale(t));
            level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.SMOKE, hitPos.x, hitPos.y, hitPos.z,
                3, 0.05, 0.05, 0.05, 0.01);
        level.playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_SHOOT,
                SoundSource.PLAYERS, 1.0f, 1.0f);
        if (target != null) {
            target.hurtServer(level, level.damageSources().playerAttack(player), damage);
            if (bullet != null && bullet.fireSeconds() > 0) {
                target.igniteForSeconds(bullet.fireSeconds());
            }
        }
    }

    private static void noAmmo(ServerPlayer player, ServerLevel level) {
        player.sendSystemMessage(Component.literal("Out of ammunition!"));
        level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK,
                SoundSource.PLAYERS, 0.5f, 2.0f);
    }

    // ---------------- grenades ----------------

    private static void throwGrenade(ServerPlayer player, ServerLevel level,
            ItemStack held, Grenade spec) {
        Snowball proj = new Snowball(level, player, held.copyWithCount(1));
        proj.shootFromRotation(player, player.getXRot(), player.getYRot(),
                0.0f, 1.5f, 1.0f);
        level.addFreshEntity(proj);
        if (!player.isCreative()) {
            held.shrink(1);
        }
        FLYING.add(new Thrown(proj, spec, level));
        level.playSound(null, player.blockPosition(), SoundEvents.SNOWBALL_THROW,
                SoundSource.PLAYERS, 1.0f, 0.8f);
    }

    private static void tick(net.minecraft.server.MinecraftServer server) {
        if (FLYING.isEmpty() && NUKES.isEmpty()) {
            return;
        }
        long now = server.getTickCount();
        for (var it = FLYING.iterator(); it.hasNext();) {
            Thrown t = it.next();
            if (t.entity().isRemoved()) {
                Vec3 pos = t.entity().position();
                t.entity().discard();
                it.remove();
                detonate(t.level(), pos, t.spec());
            }
        }
        for (var it = NUKES.iterator(); it.hasNext();) {
            PendingNuke nuke = it.next();
            if (now >= nuke.explodeAt()) {
                it.remove();
                nuke.level().explode(null, nuke.pos().x, nuke.pos().y, nuke.pos().z,
                        4.0f, false, Level.ExplosionInteraction.TNT);
            }
        }
    }

    private static void detonate(ServerLevel level, Vec3 pos, Grenade spec) {
        level.explode(null, pos.x, pos.y, pos.z, spec.power(), spec.fire(),
                spec.breakBlocks() ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
        if (spec.clouds().isEmpty()) {
            return;
        }
        AreaEffectCloud cloud = new AreaEffectCloud(level, pos.x, pos.y, pos.z);
        cloud.setRadius(spec.cloudRadius());
        cloud.setDuration(spec.cloudDuration());
        cloud.setWaitTime(10);
        cloud.setRadiusOnUse(0);
        for (Cloud c : spec.clouds()) {
            BuiltInRegistries.MOB_EFFECT
                    .get(Identifier.withDefaultNamespace(c.effect()))
                    .ifPresent(h -> cloud.addEffect(
                            new MobEffectInstance(h, c.duration(), c.level() - 1)));
        }
        level.addFreshEntity(cloud);
    }
}
