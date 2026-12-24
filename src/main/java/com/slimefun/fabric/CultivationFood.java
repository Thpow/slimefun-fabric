package com.slimefun.fabric;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

public final class CultivationFood {
    private static final String LEMON_DROP = "CLT_LEMON_DROP";
    private static final long COOLDOWN_MILLIS = 600_000L;
    private static final int EFFECT_TICKS = 12_000;
    private static final Map<ServerPlayer, Integer> LAST_LEMON_DROP_TICK = new WeakHashMap<>();

    private record Food(String message, Consumer<ServerPlayer> apply) {}
    private record Effect(Holder<MobEffect> type, int amplifier) {}

    private static final Map<String, Food> FOODS = Map.ofEntries(
            Map.entry(LEMON_DROP, new Food("You feel your palette being cleansed.", ServerPlayer::removeAllEffects)),
            Map.entry("CLT_PEANUT_BUTTER_JELLY_SANDWICH", meal(10, effect(MobEffects.STRENGTH, 2))),
            Map.entry("CLT_BACON_SANDWICH", meal(4, effect(MobEffects.STRENGTH, 0), effect(MobEffects.SPEED, 0))),
            Map.entry("CLT_SALMON_NIGIRI", meal(4, effect(MobEffects.REGENERATION, 0))),
            Map.entry("CLT_CAJUN_GARLIC_BUTTER_COD", meal(8, effect(MobEffects.REGENERATION, 1), effect(MobEffects.SPEED, 0))),
            Map.entry("CLT_SHAKSHUKA", meal(8, effect(MobEffects.HERO_OF_THE_VILLAGE, 0), effect(MobEffects.LUCK, 0))),
            Map.entry("CLT_FUGU", food(CultivationFood::fugu)),
            Map.entry("CLT_SHEPHERDS_PIE", meal(20, effect(MobEffects.REGENERATION, 1))),
            Map.entry("CLT_EGG_SALAD_SANDWICH", meal(20, effect(MobEffects.REGENERATION, 1))),
            Map.entry("CLT_CHICKEN_POT_PIE", meal(20, effect(MobEffects.JUMP_BOOST, 1), effect(MobEffects.SATURATION, 0))),
            Map.entry("CLT_CHICKEN_PASTA_BAKE", meal(10, effect(MobEffects.NIGHT_VISION, 0), effect(MobEffects.WATER_BREATHING, 0))),
            Map.entry("CLT_CHICKEN_ALFREDO_MAC_AND_CHEESE", meal(2, effect(MobEffects.FIRE_RESISTANCE, 1), effect(MobEffects.RESISTANCE, 2))),
            Map.entry("CLT_SUGARED_SKULL", meal(0, effect(MobEffects.DARKNESS, 2))),
            Map.entry("CLT_KEY_LIME_PIE", meal(12, effect(MobEffects.HASTE, 3))),
            Map.entry("CLT_TAQUITO", food(CultivationFood::taquito)),
            Map.entry("CLT_FRUIT_SALAD", meal(12, effect(MobEffects.SPEED, 2))),
            Map.entry("CLT_CAESAR_SALAD", meal(12, effect(MobEffects.SPEED, 0), effect(MobEffects.INVISIBILITY, 0), effect(MobEffects.SLOW_FALLING, 0))),
            Map.entry("CLT_BOWL_OF_STEVE", food(CultivationFood::bowlOfSteve)),
            Map.entry("CLT_BISCUIT", food(player -> launch(player, 3))),
            Map.entry("CLT_COMPRESSED_BISCUIT", food(player -> launch(player, 5))),
            Map.entry("CLT_GRILLED_SALMON_SALAD", meal(8, effect(MobEffects.REGENERATION, 0), effect(MobEffects.HEALTH_BOOST, 4))),
            Map.entry("CLT_WITHER_ROSE_SALAD", food(CultivationFood::witherRoseSalad)),
            Map.entry("CLT_ORANGE_JUICE", meal(0, effect(MobEffects.SPEED, 3))),
            Map.entry("CLT_LASAGNA", food(CultivationFood::lasagna)),
            Map.entry("CLT_SPAGHETTI", meal(2)),
            Map.entry("CLT_SPAGHETTI_AND_MEATBALLS", meal(2, effect(MobEffects.BAD_OMEN, 0))),
            Map.entry("CLT_CHEESE_BURGER", meal(8, effect(MobEffects.REGENERATION, 2))),
            Map.entry("CLT_PIZZA_CHEESE", meal(8, effect(MobEffects.SLOWNESS, 0))),
            Map.entry("CLT_PIZZA_MUSHROOM", meal(12, effect(MobEffects.SLOWNESS, 0), effect(MobEffects.HASTE, 1))),
            Map.entry("CLT_PIZZA_PEPPERONI", meal(12, effect(MobEffects.SPEED, 0), effect(MobEffects.HASTE, 0), effect(MobEffects.JUMP_BOOST, 0))),
            Map.entry("CLT_CHEESY_SCALLOPED_COURGETTE", meal(4, effect(MobEffects.NIGHT_VISION, 0), effect(MobEffects.INVISIBILITY, 0))),
            Map.entry("CLT_PECAN_PIE", meal(8, effect(MobEffects.LEVITATION, 0))),
            Map.entry("CLT_GARLIC_BUTTER_MUSHROOMS", meal(4, effect(MobEffects.GLOWING, 0))),
            Map.entry("CLT_BLUE_CANDY", food(CultivationFood::blueCandy)),
            Map.entry("CLT_SOFT_BOILED_EGG", food(CultivationFood::softBoiledEgg)),
            Map.entry("CLT_RAMEN_BEEF", meal(0, effect(MobEffects.HEALTH_BOOST, 0))),
            Map.entry("CLT_RAMEN_CHICKEN", meal(0, effect(MobEffects.HEALTH_BOOST, 0))),
            Map.entry("CLT_RAMEN_SEAFOOD", meal(0, effect(MobEffects.HEALTH_BOOST, 0))),
            Map.entry("CLT_RAMEN_BEEF_HEARTY", meal(999, effect(MobEffects.HEALTH_BOOST, 1), effect(MobEffects.SPEED, 0))),
            Map.entry("CLT_RAMEN_CHICKEN_HEARTY", meal(999, effect(MobEffects.HEALTH_BOOST, 1), effect(MobEffects.SPEED, 0))),
            Map.entry("CLT_RAMEN_SEAFOOD_HEARTY", meal(999, effect(MobEffects.HEALTH_BOOST, 1), effect(MobEffects.SPEED, 0))),
            Map.entry("CLT_BAGEL", meal(5)),
            Map.entry("CLT_BAGEL_BITE", new Food("Ouch!", CultivationFood::bagelBite)),
            Map.entry("CLT_BAGEL_CREAM_CHEESE", meal(10, effect(MobEffects.HEALTH_BOOST, 0))),
            Map.entry("CLT_MEATLOAF", meal(999, effect(MobEffects.HEALTH_BOOST, 3), effect(MobEffects.RESISTANCE, 2), effect(MobEffects.HASTE, 1), effect(MobEffects.SLOWNESS, 1))),
            Map.entry("CLT_SAUSAGE", meal(2)),
            Map.entry("CLT_SOYLENT", meal(0, effect(MobEffects.BAD_OMEN, 0), effect(MobEffects.WEAKNESS, 3))),
            Map.entry("CLT_TATER_TOTS", meal(1, effect(MobEffects.SPEED, 1))),
            Map.entry("CLT_SWEET_BEEHIVE", food(CultivationFood::sweetBeehive)),
            Map.entry("CLT_CINNAMON_ROLL", meal(8, effect(MobEffects.LEVITATION, 0), effect(MobEffects.SLOW_FALLING, 0))));

    private CultivationFood() {}

    static boolean handles(String id) {
        return id != null && FOODS.containsKey(id);
    }

    static void register() {
        UseItemCallback.EVENT.register((player, level, hand) -> use(player, hand));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> use(player, hand));
    }

    private static InteractionResult use(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer) || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        var stack = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(stack);
        Food food = id == null ? null : FOODS.get(id);
        if (food == null) {
            return InteractionResult.PASS;
        }
        var server = serverPlayer.level().getServer();
        if (SlimefunItems.disabledFor(server, id) || !Researches.isUnlocked(player, id)) {
            return InteractionResult.FAIL;
        }
        var storage = SlimefunStorage.get(server);
        var uuid = player.getUUID();
        long now = System.currentTimeMillis();
        if (LEMON_DROP.equals(id)) {
            int tick = server.getTickCount();
            if (LAST_LEMON_DROP_TICK.getOrDefault(serverPlayer, tick - 1) == tick) {
                return InteractionResult.FAIL;
            }
            LAST_LEMON_DROP_TICK.put(serverPlayer, tick);
            storage.setCultivationSatiatedUntil(uuid, 0);
        } else {
            if (now < storage.cultivationSatiatedUntil(uuid)) {
                player.sendSystemMessage(Component.literal(
                        "You aren't hungry yet! You can only eat once every half a day (10 mins)"));
                return InteractionResult.FAIL;
            }
            storage.setCultivationSatiatedUntil(uuid, now + COOLDOWN_MILLIS);
        }
        stack.shrink(1);
        player.sendSystemMessage(Component.literal(food.message()));
        food.apply().accept(serverPlayer);
        return InteractionResult.SUCCESS_SERVER;
    }

    private static Food food(Consumer<ServerPlayer> apply) {
        return new Food("Lovely! You're all full up.", apply);
    }

    private static Food meal(int healing, Effect... effects) {
        return food(player -> apply(player, healing, effects));
    }

    private static Effect effect(Holder<MobEffect> type, int amplifier) {
        return new Effect(type, amplifier);
    }

    private static void apply(ServerPlayer player, int healing, Effect... effects) {
        player.setHealth(Math.min(player.getMaxHealth(), player.getHealth() + healing));
        for (Effect effect : effects) {
            player.addEffect(new MobEffectInstance(effect.type(), EFFECT_TICKS, effect.amplifier()));
        }
    }

    private static void fugu(ServerPlayer player) {
        if (ThreadLocalRandom.current().nextDouble() <= 0.33) {
            player.hurtServer(player.level(), player.damageSources().generic(), 999);
        } else {
            apply(player, 2, effect(MobEffects.STRENGTH, 4));
        }
    }

    private static void taquito(ServerPlayer player) {
        apply(player, 8);
        spawn(player, EntityTypes.IRON_GOLEM, golem -> golem.setPlayerCreated(true));
    }

    private static void bowlOfSteve(ServerPlayer player) {
        apply(player, 0, effect(MobEffects.MINING_FATIGUE, 9), effect(MobEffects.SLOWNESS, 5),
                effect(MobEffects.STRENGTH, 9));
        player.setHealth(1);
    }

    private static void launch(ServerPlayer player, double velocity) {
        player.setDeltaMovement(0, velocity, 0);
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
    }

    private static void witherRoseSalad(ServerPlayer player) {
        apply(player, 0, effect(MobEffects.WITHER, 1), effect(MobEffects.HEALTH_BOOST, 19));
        apply(player, 999);
    }

    private static void lasagna(ServerPlayer player) {
        apply(player, 0, effect(MobEffects.REGENERATION, 1), effect(MobEffects.RESISTANCE, 1));
        apply(player, 999);
    }

    private static void blueCandy(ServerPlayer player) {
        spawn(player, EntityTypes.ALLAY, allay -> ((DancingAllay) allay).slimefun$startDancing());
    }

    private static void softBoiledEgg(ServerPlayer player) {
        apply(player, 2);
        if (ThreadLocalRandom.current().nextDouble() <= 0.4) {
            spawn(player, EntityTypes.CHICKEN, chicken -> {});
        }
    }

    private static void bagelBite(ServerPlayer player) {
        ServerLevel level = player.level();
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < 50; i++) {
            level.sendParticles(ParticleTypes.FLAME,
                    player.getX() + random.nextDouble(-1, 1.1),
                    player.getY() + 1 + random.nextDouble(-1, 1.1),
                    player.getZ() + random.nextDouble(-1, 1.1), 1, 0, 0, 0, 0);
        }
        player.connection.send(new ClientboundSoundPacket(Holder.direct(SoundEvents.GENERIC_EXTINGUISH_FIRE),
                SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0f, 1.0f, random.nextLong()));
        player.setRemainingFireTicks(40);
        player.getFoodData().setFoodLevel(10);
    }

    private static void sweetBeehive(ServerPlayer player) {
        for (int i = 0; i < 4; i++) {
            spawn(player, EntityTypes.BEE, bee -> {});
        }
    }

    private static <T extends Mob> void spawn(ServerPlayer player, EntityType<T> type, Consumer<T> setup) {
        ServerLevel level = player.level();
        var random = ThreadLocalRandom.current();
        double x = player.getX() + random.nextInt(-2, 3);
        double y = player.getY() + random.nextInt(-2, 3);
        double z = player.getZ() + random.nextInt(-2, 3);
        T mob = type.create(level, EntitySpawnReason.COMMAND);
        if (mob != null) {
            mob.snapTo(x, y, z, player.getYRot(), player.getXRot());
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(x, y, z)),
                    EntitySpawnReason.COMMAND, null);
            setup.accept(mob);
            level.addFreshEntityWithPassengers(mob);
        }
    }

    public interface DancingAllay {
        void slimefun$startDancing();
    }
}
