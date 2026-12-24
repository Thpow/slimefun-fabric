package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.item.Backpacks;
import com.slimefun.fabric.item.Gadgets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.core.particles.ColorParticleOption;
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
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * SlimefunWarfare mechanics, data-driven by item fields:
 *   "gun":     {"damage": H, "range": R, "min_range": M,
 *               "cooldown_ticks": T, "ammo_free": true|false}
 *              Right-click launches a llama-spit projectile (a shulker
 *              bullet for energy guns). Damage is in half-hearts and only
 *              applies between M and R blocks from the shooter. Consumes ONE
 *              item carrying a "bullet" field unless ammo_free.
 *   "bullet":  {"multiplier": M, "fire": true|false}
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
            int cloudDuration, float cloudRadius, int cloudColor,
            List<Cloud> clouds) {}

    private record Bullet(float multiplier, boolean fire) {}

    private static final double BULLET_SPEED = 20;
    private static final double ENERGY_SPEED = 10;

    private static final Map<String, Gun> GUNS = new HashMap<>();
    private static final Map<String, Bullet> BULLETS = new HashMap<>();
    private static final Map<String, Grenade> GRENADES = new HashMap<>();
    private static final Map<ItemStack, Long> COOLDOWNS = new WeakHashMap<>();

    private Warfare() {}

    public static void init() {
        GUNS.clear();
        BULLETS.clear();
        GRENADES.clear();
        COOLDOWNS.clear();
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
                        b.has("fire") && b.get("fire").getAsBoolean()));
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
                        switch (id) {
                            case "NITROGEN_TRIIODIDE_GRENADE" -> 0x800080;
                            case "ARSENIC_GRENADE" -> 0x808080;
                            case "THIOACETONE_GRENADE" -> 0xFFA500;
                            case "OSMIUM_DUST_GRENADE" -> 0x0000FF;
                            default -> -1;
                        },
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
        DispenseItemBehavior tntBehavior = DispenserBlock.DISPENSER_REGISTRY.getOrDefault(
                Items.TNT, new DefaultDispenseItemBehavior());
        DispenserBlock.registerBehavior(Items.TNT, (source, stack) ->
                "NUCLEAR_BOMB".equals(SlimefunItems.idOf(stack)) ? stack : tntBehavior.dispense(source, stack));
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
            if (sl.addFreshEntity(new WarfareNuke(sl, pos, sp)) && !player.isCreative()) {
                held.shrink(1);
            }
            return InteractionResult.SUCCESS;
        }
        if (heldId == null) {
            return InteractionResult.PASS;
        }
        Gun gun = GUNS.get(heldId);
        if (gun != null) {
            fireGun(sp, sl, held, gun, false);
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
            fireGun(sp, sl, held, gun, false);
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
            ItemStack held, Gun gun, boolean automatic) {
        long now = level.getServer().getTickCount();
        Long last = COOLDOWNS.get(held);
        if (last != null && now - last < gun.cooldownTicks()) {
            if (!automatic) {
                player.sendSystemMessage(Component.literal("The gun is still reloading!")
                        .withStyle(ChatFormatting.RED));
            }
            return;
        }
        COOLDOWNS.put(held, now);
        // Upstream guns prefer offhand ammo; the Energy Rifle uses stored charge.
        boolean fire;
        float multiplier = 1.0f;
        if (gun.energyCost() > 0) {
            if (Gadgets.charge(held) < gun.energyCost()) {
                return;
            }
            Gadgets.setCharge(held, Gadgets.charge(held) - gun.energyCost(), gun.maxCharge());
            fire = gun.energyFire();
        } else if (gun.ammoFree()) {
            fire = false;
        } else {
            Bullet bullet = takeBullet(player);
            if (bullet == null) {
                noAmmo(player, level);
                return;
            }
            fire = bullet.fire();
            multiplier = bullet.multiplier();
        }
        // Upstream truncates the multiplied damage to an int.
        Shot shot = new Shot(player.getEyePosition(), gun.minRange(), gun.range(),
                (int) (gun.damage() * multiplier), fire);
        Projectile proj = gun.energyCost() > 0
                ? new EnergyBolt(level, shot) : new GunBullet(level, shot);
        proj.setOwner(player);
        proj.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
        proj.setDeltaMovement(player.getViewVector(1.0f)
                .scale(gun.energyCost() > 0 ? ENERGY_SPEED : BULLET_SPEED));
        level.addFreshEntity(proj);
        level.playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_SHOOT,
                SoundSource.PLAYERS, 1.0f, 1.0f);
    }

    /** Consumes one bullet: offhand first, then the inventory, looking inside backpacks. */
    private static Bullet takeBullet(ServerPlayer player) {
        Bullet bullet = takeBullet(player, player.getOffhandItem());
        for (int i = 0; bullet == null && i < player.getInventory().getContainerSize(); i++) {
            bullet = takeBullet(player, player.getInventory().getItem(i));
        }
        return bullet;
    }

    private static Bullet takeBullet(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        String id = SlimefunItems.idOf(stack);
        Bullet bullet = BULLETS.get(id);
        if (bullet != null) {
            stack.shrink(1);
            return bullet;
        }
        if (Backpacks.sizeOf(id) == null) {
            return null;
        }
        SimpleContainer contents = Backpacks.storage(player, stack);
        for (int i = 0; bullet == null && i < contents.getContainerSize(); i++) {
            bullet = takeBullet(player, contents.getItem(i));
        }
        if (bullet != null) {
            Backpacks.saveBackpack(player, stack, contents);
        }
        return bullet;
    }

    /** Upstream PyroListener: dropped Pyro Powder set alight by a block explodes. */
    public static void onCombustByBlock(Entity entity) {
        if (entity instanceof ItemEntity item && !item.isRemoved()
                && entity.level() instanceof ServerLevel level
                && "PYRO_POWDER".equals(SlimefunItems.idOf(item.getItem()))
                && !SlimefunItems.disabledFor(level.getServer(), "PYRO_POWDER")) {
            item.discard();
            level.explode(null, item.getX(), item.getY(), item.getZ(), 3.0f,
                    Level.ExplosionInteraction.BLOCK);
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
        Snowball proj = new Snowball(level, player, held.copyWithCount(1)) {
            @Override
            protected void onHit(HitResult hit) {
                super.onHit(hit);
                Vec3 pos = switch (hit) {
                    case BlockHitResult block ->
                            Vec3.atLowerCornerOf(block.getBlockPos().relative(block.getDirection()));
                    case EntityHitResult entity -> entity.getEntity().position();
                    default -> null;
                };
                if (pos != null) {
                    detonate(level, pos, spec);
                }
            }

            @Override
            public boolean shouldBeSaved() {
                return false;
            }
        };
        proj.shootFromRotation(player, player.getXRot(), player.getYRot(),
                0.0f, 1.5f, 1.0f);
        level.addFreshEntity(proj);
        if (!player.isCreative()) {
            held.shrink(1);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.SNOWBALL_THROW,
                SoundSource.PLAYERS, 1.0f, 0.8f);
    }

    static void tick(net.minecraft.server.MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            autoshoot(player);
        }
    }

    static void autoshoot(ServerPlayer player) {
        if (player.isShiftKeyDown() && !player.getAbilities().flying && !player.isSpectator()) {
            ItemStack held = player.getMainHandItem();
            String id = SlimefunItems.idOf(held);
            Gun gun = GUNS.get(id);
            if (gun != null && !SlimefunItems.disabledFor(player.level().getServer(), id)
                    && Researches.isUnlocked(player, id)) {
                fireGun(player, player.level(), held, gun, true);
            }
        }
    }

    public static boolean isNuke(Entity entity) {
        return entity instanceof WarfareNuke;
    }

    private static final class WarfareNuke extends PrimedTnt {
        WarfareNuke(ServerLevel level, BlockPos pos, ServerPlayer owner) {
            super(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, owner);
            setFuse(100);
        }

        @Override
        public void tick() {
            if (getFuse() > 1) {
                super.tick();
                return;
            }
            setFuse(2);
            super.tick();
            discard();
            if (level() instanceof ServerLevel level) {
                level.explode(this, getX(), getY(), getZ(), 100.0f, true, Level.ExplosionInteraction.TNT);
            }
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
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
        if (spec.cloudColor() >= 0) {
            cloud.setCustomParticle(ColorParticleOption.create(
                    ParticleTypes.ENTITY_EFFECT, 0xFF000000 | spec.cloudColor()));
        }
        level.addFreshEntity(cloud);
    }
}
