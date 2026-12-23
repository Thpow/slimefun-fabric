package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Source-backed HotbarPets behaviors that are not covered by Mechanics'
 * generic pet_use and pet_produce fields. All item identities remain ordinary
 * vanilla stacks carrying the existing Slimefun custom-data marker.
 *
 * <p>This class is a separate Fabric entrypoint so the behavior does not
 * require changes to Mechanics or SlimefunMod.
 */
public final class HotbarPetMechanics implements ModInitializer {

    private record PetBehavior(
            String action, String passive, String food, String effect, int duration, int level,
            String damage, float consumeChance, String reward) {}

    private record PendingMeal(net.minecraft.world.item.Item item, int initialCount, boolean pig) {}

    private static final Map<String, PetBehavior> BEHAVIORS = new HashMap<>();
    private static final Map<UUID, PendingMeal> PENDING_MEALS = new HashMap<>();
    private static final Map<UUID, Boolean> MEAL_STARTED = new HashMap<>();
    private static final Map<UUID, Long> FOOD_WARNING_TICKS = new HashMap<>();
    private static final String ID_KEY = "slimefun_id";
    private static final String PROJECTILE_TAG = "sf_hotbarpets_projectile";

    @Override
    public void onInitialize() {
        loadBehaviors();
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            rememberMeal(serverPlayer, player.getItemInHand(hand));
            return usePet(serverPlayer, level, player.getItemInHand(hand));
        });
        // Vanilla places player-head pets before the item-use callback when the
        // player aims at a block. Upstream GeneralListener cancels placement;
        // handling the block interaction here preserves the item and still runs
        // the pet's right-click ability.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            String id = SlimefunItems.idOf(player.getItemInHand(hand));
            if (id == null || !id.startsWith("HOTBAR_PET_")) {
                return InteractionResult.PASS;
            }
            InteractionResult result = usePet(serverPlayer, level, player.getItemInHand(hand));
            return result == InteractionResult.PASS ? InteractionResult.FAIL : result;
        });
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 2000 == 0) {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    playProductionSounds(player);
                }
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                completeMeal(player);
                ItemStack helmet = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
                String helmetId = SlimefunItems.idOf(helmet);
                if (helmetId != null && helmetId.startsWith("HOTBAR_PET_")) {
                    ItemStack copy = helmet.copy();
                    player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
                    if (!player.getInventory().add(copy)) {
                        player.drop(copy, false, net.minecraft.util.Prediction.SERVER_ONLY);
                    }
                }
            }
            for (ServerLevel level : server.getAllLevels()) {
                for (Entity entity : level.getAllEntities()) {
                    if (entity instanceof net.minecraft.world.entity.monster.Phantom phantom
                            && phantom.getTarget() instanceof ServerPlayer target) {
                        PetBehavior panda = BEHAVIORS.get("HOTBAR_PET_PANDA");
                        if (panda != null && "phantom_protection".equals(panda.passive())
                                && hasPet(target, "HOTBAR_PET_PANDA")
                                && consumeFood(target, panda.food())) {
                            phantom.discard();
                        }
                    }
                    // Upstream removes its marked levitation arrow as soon as
                    // the projectile hit lands. Fabric has no common projectile-hit
                    // event, so the server tick observes the same terminal states.
                    if (entity instanceof Arrow arrow
                            && arrow.entityTags().contains(PROJECTILE_TAG)
                            && (arrow.horizontalCollision || arrow.verticalCollision
                                    || arrow.getDeltaMovement().lengthSqr() < 0.0001D)) {
                        arrow.discard();
                    }
                }
            }
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> {
                    PENDING_MEALS.remove(handler.getPlayer().getUUID());
                    MEAL_STARTED.remove(handler.getPlayer().getUUID());
                    FOOD_WARNING_TICKS.remove(handler.getPlayer().getUUID());
                });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(
                (entity, source, amount) -> allowDamage(entity, source));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (source.getEntity() instanceof ServerPlayer killer) {
                PetBehavior eyamaz = BEHAVIORS.get("HOTBAR_PET_EYAMAZ");
                if (eyamaz != null && eyamaz.reward() != null) {
                    var reward = BuiltInRegistries.ITEM.getValue(
                            Identifier.withDefaultNamespace(eyamaz.reward()));
                    if (reward == null || reward == Items.AIR) {
                        return;
                    }
                    for (int slot = 0; slot < 9; slot++) {
                        if (!"HOTBAR_PET_EYAMAZ".equals(
                                SlimefunItems.idOf(killer.getInventory().getItem(slot)))) {
                            continue;
                        }
                        ItemStack pie = new ItemStack(reward);
                        pie.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                                net.minecraft.network.chat.Component.literal("Soul Pie"));
                        entity.level().addFreshEntity(
                                new net.minecraft.world.entity.item.ItemEntity(
                                        entity.level(), entity.getX(), entity.getY(), entity.getZ(), pie));
                    }
                }
            }
        });
    }

    private static void loadBehaviors() {
        BEHAVIORS.clear();
        try (var in = HotbarPetMechanics.class.getResourceAsStream(
                "/slimefun/addons/hotbarpets.json")) {
            if (in == null) {
                SlimefunMod.LOGGER.warn("HotbarPets annotations were not found.");
                return;
            }
            JsonObject root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
            JsonObject annotations = root.getAsJsonObject("hotbarpet_behaviors");
            for (Map.Entry<String, JsonElement> entry : annotations.entrySet()) {
                JsonObject data = entry.getValue().getAsJsonObject();
                BEHAVIORS.put(entry.getKey(), new PetBehavior(
                        value(data, "action"),
                        value(data, "passive"),
                        value(data, "food"),
                        value(data, "effect"),
                        integer(data, "duration", 200),
                        integer(data, "level", 1),
                        value(data, "damage"),
                        data.has("consume_chance") ? data.get("consume_chance").getAsFloat() : 1.0F,
                        value(data, "reward")));
            }
        } catch (java.io.IOException | IllegalStateException exception) {
            SlimefunMod.LOGGER.warn("Failed to load HotbarPets behavior annotations.", exception);
        }
    }

    private static void rememberMeal(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty() || stack.get(net.minecraft.core.component.DataComponents.FOOD) == null) {
            return;
        }
        PetBehavior pigPet = BEHAVIORS.get("HOTBAR_PET_PIG");
        PetBehavior zombiePet = BEHAVIORS.get("HOTBAR_PET_ZOMBIE");
        boolean pig = pigPet != null && "meal_bonus".equals(pigPet.passive())
                && hasPet(player, "HOTBAR_PET_PIG") && hasFood(player, pigPet.food());
        boolean zombie = stack.is(Items.ROTTEN_FLESH) && zombiePet != null
                && "rotten_flesh".equals(zombiePet.passive())
                && hasPet(player, "HOTBAR_PET_ZOMBIE");
        if (!pig && !zombie) {
            return;
        }
        UUID id = player.getUUID();
        PENDING_MEALS.put(id, new PendingMeal(stack.getItem(), countItem(player, stack.getItem()), pig));
        MEAL_STARTED.put(id, false);
    }

    private static void completeMeal(ServerPlayer player) {
        UUID id = player.getUUID();
        PendingMeal meal = PENDING_MEALS.get(id);
        if (meal == null) {
            return;
        }
        if (player.isUsingItem() && player.getUseItem().is(meal.item())) {
            MEAL_STARTED.put(id, true);
            return;
        }
        if (!MEAL_STARTED.getOrDefault(id, false)) {
            return;
        }
        if (countItem(player, meal.item()) < meal.initialCount()) {
            if (meal.pig()) {
                if (consumeFood(player, "carrot")) {
                    var foodData = player.getFoodData();
                    foodData.setSaturation(foodData.getSaturationLevel() + 8.0F);
                    player.removeEffect(MobEffects.POISON);
                }
            } else {
                player.removeEffect(MobEffects.HUNGER);
            }
        }
        PENDING_MEALS.remove(id);
        MEAL_STARTED.remove(id);
    }

    private static int countItem(ServerPlayer player, net.minecraft.world.item.Item item) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static String value(JsonObject object, String key) {
        return object.has(key) ? object.get(key).getAsString() : null;
    }

    private static int integer(JsonObject object, String key, int fallback) {
        return object.has(key) ? object.get(key).getAsInt() : fallback;
    }

    private static boolean consumeFood(ServerPlayer player, String foodId) {
        if (foodId == null) {
            return true;
        }
        var item = BuiltInRegistries.ITEM.getValue(
                Identifier.withDefaultNamespace(foodId.toLowerCase()));
        if (item == null || item == Items.AIR) {
            return false;
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) {
                stack.shrink(1);
                return true;
            }
        }
        long tick = ((ServerLevel) player.level()).getServer().getTickCount();
        long lastWarning = FOOD_WARNING_TICKS.getOrDefault(player.getUUID(), -40L);
        if (tick - lastWarning >= 40) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Feed this pet its favourite food first."));
            FOOD_WARNING_TICKS.put(player.getUUID(), tick);
        }
        return false;
    }

    private static InteractionResult usePet(ServerPlayer player, Level level, ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        PetBehavior behavior = id == null ? null : BEHAVIORS.get(id);
        if (behavior == null || behavior.action() == null) {
            return InteractionResult.PASS;
        }
        if (!consumeFood(player, behavior.food())) {
            return InteractionResult.FAIL;
        }
        applyAction(player, level, id, behavior);
        return InteractionResult.CONSUME;
    }

    private static void applyAction(ServerPlayer player, Level level, String petId, PetBehavior behavior) {
        if (behavior.effect() != null) {
            BuiltInRegistries.MOB_EFFECT
                    .get(Identifier.withDefaultNamespace(behavior.effect()))
                    .ifPresent(effect -> player.addEffect(new MobEffectInstance(
                            effect, behavior.duration(), Math.max(0, behavior.level() - 1))));
        }
        playUseSound(player, petId);
        switch (behavior.action()) {
            case "fireball" -> shoot(player, "fireball", 1.0);
            case "dragon_fireball" -> shoot(player, "dragon_fireball", 1.0);
            case "ender_pearl" -> shoot(player, "ender_pearl", 1.5);
            case "levitation_arrow" -> {
                EntityType<?> arrowType = EntityLookup.byId("arrow");
                Entity arrowEntity = arrowType == null ? null
                        : createProjectile(player, arrowType, 2.5);
                if (arrowEntity instanceof Arrow arrow) {
                    arrow.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 10, 0));
                    arrow.addTag(PROJECTILE_TAG);
                }
            }
            case "explode" -> {
                // Upstream CreeperPet spawns an ordinary primed TNT entity at
                // the player rather than causing an immediate explosion.
                level.addFreshEntity(new net.minecraft.world.entity.item.PrimedTnt(
                        level, player.getX(), player.getY(), player.getZ(), null));
            }
            case "sleep" -> {
                ServerLevel serverLevel = (ServerLevel) player.level();
                var clockKey = net.minecraft.world.clock.WorldClocks.OVERWORLD;
                var clock = serverLevel.getServer().registryAccess()
                        .lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK)
                        .getOrThrow(clockKey);
                serverLevel.getServer().overworld().clockManager().setTotalTicks(clock, 0L);
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 2));
            }
            case "open_ender_chest" -> player.openMenu(
                    new net.minecraft.world.SimpleMenuProvider(
                            (id, inventory, user) ->
                                    new net.minecraft.world.inventory.ChestMenu(
                                            net.minecraft.world.inventory.MenuType.GENERIC_9x3,
                                            id, inventory, player.getEnderChestInventory(), 3),
                            net.minecraft.network.chat.Component.literal("Ender Chest")));
            case "open_workbench" -> player.openMenu(
                    new net.minecraft.world.SimpleMenuProvider(
                            (id, inventory, user) ->
                                    new net.minecraft.world.inventory.CraftingMenu(
                                            id, inventory,
                                            net.minecraft.world.inventory.ContainerLevelAccess.NULL),
                            net.minecraft.network.chat.Component.literal("Crafting")));
            case "clear_negative" -> {
                // Upstream CowPet removes this fixed legacy effect list, not
                // every effect in the modern harmful category.
                for (var effect : java.util.List.of(
                        MobEffects.BLINDNESS, MobEffects.NAUSEA, MobEffects.HUNGER,
                        MobEffects.POISON, MobEffects.SLOWNESS,
                        MobEffects.MINING_FATIGUE, MobEffects.WEAKNESS, MobEffects.WITHER)) {
                    player.removeEffect(effect);
                }
            }
            case "patriot" -> {
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0));
                player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 0));
                player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 200, 0));
                player.addEffect(new MobEffectInstance(MobEffects.SATURATION, 100, 0));
            }
            default -> {
                // Effect-only actions are intentionally supported by the
                // generic effect field above.
            }
        }
    }

    private static void playUseSound(ServerPlayer player, String petId) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        net.minecraft.sounds.SoundEvent sound = switch (petId) {
            case "HOTBAR_PET_CREEPER" -> net.minecraft.sounds.SoundEvents.CREEPER_PRIMED;
            case "HOTBAR_PET_ENDER_CHEST" -> net.minecraft.sounds.SoundEvents.ENDERMAN_TELEPORT;
            case "HOTBAR_PET_DRAGON" -> net.minecraft.sounds.SoundEvents.ENDER_DRAGON_AMBIENT;
            case "HOTBAR_PET_ENDER_MAN" -> net.minecraft.sounds.SoundEvents.ENDERMAN_AMBIENT;
            case "HOTBAR_PET_IRON_GOLEM" -> net.minecraft.sounds.SoundEvents.IRON_GOLEM_STEP;
            case "HOTBAR_PET_PHANTOM" -> net.minecraft.sounds.SoundEvents.PHANTOM_AMBIENT;
            case "HOTBAR_PET_SHULKER" -> net.minecraft.sounds.SoundEvents.SHULKER_AMBIENT;
            case "HOTBAR_PET_MRCOOKIESLIME" -> net.minecraft.sounds.SoundEvents.SLIME_BLOCK_STEP;
            case "HOTBAR_PET_PATRIOT" -> net.minecraft.sounds.SoundEvents.ZOMBIE_CONVERTED_TO_DROWNED;
            case "HOTBAR_PET_SPIDER" -> net.minecraft.sounds.SoundEvents.SPIDER_AMBIENT;
            case "HOTBAR_PET_WORKBENCH" -> net.minecraft.sounds.SoundEvents.WOODEN_BUTTON_CLICK_ON;
            default -> null;
        };
        if (sound != null) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    sound, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 2.0F);
        } else if ("HOTBAR_PET_COW".equals(petId) || "HOTBAR_PET_PURPLICIOUS_COW".equals(petId)) {
            var cowSounds = net.minecraft.sounds.SoundEvents.COW_SOUNDS.get(
                    net.minecraft.world.entity.animal.cow.CowSoundVariants.SoundSet.CLASSIC);
            if (cowSounds != null) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        cowSounds.ambientSound(), net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 2.0F);
            }
        }
    }

    private static void playProductionSounds(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        int wheatSeeds = countItem(player, Items.WHEAT_SEEDS);
        int redMushrooms = countItem(player, Items.RED_MUSHROOM);
        int goldenCarrots = countItem(player, Items.GOLDEN_CARROT);
        for (int slot = 0; slot < 9; slot++) {
            String id = SlimefunItems.idOf(player.getInventory().getItem(slot));
            if (id == null) {
                continue;
            }
            net.minecraft.sounds.SoundEvent sound = null;
            float volume = 1.0F;
            switch (id) {
                case "HOTBAR_PET_CHICKEN" -> {
                    if (wheatSeeds > 0) {
                        wheatSeeds--;
                        sound = net.minecraft.sounds.SoundEvents.CHICKEN_EGG;
                    }
                }
                case "HOTBAR_PET_FISH" -> {
                    if (wheatSeeds > 0) {
                        wheatSeeds--;
                        sound = net.minecraft.sounds.SoundEvents.WATER_AMBIENT;
                    }
                }
                case "HOTBAR_PET_MOOSHROOM" -> {
                    if (redMushrooms > 0) {
                        redMushrooms--;
                        var cowSounds = net.minecraft.sounds.SoundEvents.COW_SOUNDS.get(
                                net.minecraft.world.entity.animal.cow.CowSoundVariants.SoundSet.CLASSIC);
                        if (cowSounds != null) {
                            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                                    cowSounds.ambientSound(), net.minecraft.sounds.SoundSource.PLAYERS,
                                    1.0F, 2.0F);
                        }
                    }
                }
                case "HOTBAR_PET_GOLDEN_COW" -> {
                    if (goldenCarrots > 0) {
                        goldenCarrots--;
                        var cowSounds = net.minecraft.sounds.SoundEvents.COW_SOUNDS.get(
                                net.minecraft.world.entity.animal.cow.CowSoundVariants.SoundSet.CLASSIC);
                        if (cowSounds != null) {
                            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                                    cowSounds.ambientSound(), net.minecraft.sounds.SoundSource.PLAYERS,
                                    0.8F, 2.0F);
                        }
                    }
                }
                default -> {
                }
            }
            if (sound != null) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        sound, net.minecraft.sounds.SoundSource.PLAYERS, volume, 2.0F);
            }
        }
    }

    private static void playDamageSound(ServerPlayer player, String petId, String cause) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        net.minecraft.sounds.SoundEvent sound = switch (cause) {
            case "explosion" -> "HOTBAR_PET_CREEPER".equals(petId)
                    ? net.minecraft.sounds.SoundEvents.CREEPER_PRIMED : null;
            case "lava" -> "HOTBAR_PET_MAGMA_CUBE".equals(petId)
                    ? net.minecraft.sounds.SoundEvents.MAGMA_CUBE_JUMP : null;
            case "fall" -> "HOTBAR_PET_SLIME".equals(petId)
                    || "HOTBAR_PET_MRCOOKIESLIME".equals(petId)
                    ? net.minecraft.sounds.SoundEvents.SLIME_BLOCK_STEP : null;
            case "wither" -> "HOTBAR_PET_WITHER".equals(petId)
                    ? net.minecraft.sounds.SoundEvents.WITHER_AMBIENT : null;
            case "fire" -> "HOTBAR_PET_BLAZE".equals(petId)
                    ? net.minecraft.sounds.SoundEvents.BLAZE_AMBIENT : null;
            default -> null;
        };
        if (sound != null) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    sound, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 2.0F);
        }
    }

    private static void shoot(ServerPlayer player, String typeId, double speed) {
        EntityType<?> type = EntityLookup.byId(typeId);
        if (type == null) {
            return;
        }
        createProjectile(player, type, speed);
    }

    private static Entity createProjectile(ServerPlayer player, EntityType<?> type, double speed) {
        Entity entity = type.create(player.level(), net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        if (entity == null) {
            return null;
        }
        Vec3 look = player.getLookAngle();
        entity.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
        if (entity instanceof Projectile projectile) {
            projectile.setOwner(player);
            projectile.shoot(look.x, look.y, look.z, (float) speed, 0.0F);
        } else {
            entity.setDeltaMovement(look.scale(speed));
        }
        player.level().addFreshEntity(entity);
        return entity;
    }

    private static boolean allowDamage(LivingEntity entity, DamageSource source) {
        if (!(entity instanceof ServerPlayer player)) {
            return true;
        }
        String cause = source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)
                ? "explosion"
                : source.is(net.minecraft.tags.DamageTypeTags.IS_FALL) ? "fall"
                : source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) ? "fire"
                : source.is(net.minecraft.tags.DamageTypeTags.IS_DROWNING) ? "drown"
                : source.type().msgId().equals("wither") ? "wither"
                : null;
        if (source.type().msgId().equals("lava")) {
            cause = "lava";
        }
        if (cause == null) {
            return true;
        }
        for (Map.Entry<String, PetBehavior> pet : BEHAVIORS.entrySet()) {
            PetBehavior behavior = pet.getValue();
            if (!cause.equals(behavior.damage()) || !hasPet(player, pet.getKey())) {
                continue;
            }
            if (!hasFood(player, behavior.food())) {
                continue;
            }
            if (player.getRandom().nextFloat() < behavior.consumeChance()) {
                consumeFood(player, behavior.food());
            }
            if ("wither".equals(cause)) {
                player.removeEffect(MobEffects.WITHER);
            }
            if ("fire".equals(cause)) {
                player.clearFire();
            }
            playDamageSound(player, pet.getKey(), cause);
            return false;
        }
        return true;
    }

    private static boolean hasFood(ServerPlayer player, String foodId) {
        if (foodId == null) {
            return true;
        }
        var item = BuiltInRegistries.ITEM.getValue(
                Identifier.withDefaultNamespace(foodId.toLowerCase()));
        if (item == null) {
            return false;
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(item)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasPet(ServerPlayer player, String id) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            if (data != null && id.equals(data.copyTag().getString(ID_KEY).orElse(null))) {
                return true;
            }
        }
        return false;
    }
}
