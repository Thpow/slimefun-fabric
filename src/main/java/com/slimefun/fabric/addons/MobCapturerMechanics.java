package com.slimefun.fabric.addons;

import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.api.SlimefunAddon;
import com.slimefun.fabric.api.SlimefunAddonRegistry;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * MobCapturer's cannon/pellet implementation.
 *
 * <p>The original addon makes a snowball projectile and only captures a
 * supported living entity after that projectile hits it. Fabric exposes no
 * projectile-hit callback in the APIs used by this port, so this implementation
 * fires the visible snowball and resolves the aimed, unobstructed entity hit as
 * a hitscan at fire time. Captured entity NBT is stored in vanilla custom_data,
 * and the Mob Egg restores it when used on a block.
 *
 * <p>Register this class as a {@code slimefun:addon} entrypoint to activate the
 * callbacks. The repository's shared entrypoint/startup files are intentionally
 * not modified by this isolated port.
 */
public final class MobCapturerMechanics implements SlimefunAddon {

    private static final String CANNON_ID = "MOB_CANNON";
    private static final String PELLET_ID = "MOB_CAPTURING_PELLET";
    private static final String EGG_PREFIX = "MOB_EGG_";
    private static final String CAPTURE_DATA_KEY = "mobcapturer_entity";
    private static final double RANGE = 32.0;

    /** Entity registry path -> Mob Egg id, derived from item release declarations. */
    private static final Map<String, String> EGG_IDS = new HashMap<>();

    @Override
    public void onSlimefunRegister(SlimefunAddonRegistry registry) {
        loadEggs();
        loadIgnoredNames();
        UseItemCallback.EVENT.register(MobCapturerMechanics::fireCannon);
        UseBlockCallback.EVENT.register(MobCapturerMechanics::releaseEgg);
    }

    private static void loadIgnoredNames() {
        IGNORED_MOB_NAMES.clear();
        try (java.io.InputStream in = MobCapturerMechanics.class
                .getResourceAsStream("/slimefun/addons/mobcapturer.json")) {
            if (in == null) {
                return;
            }
            com.google.gson.JsonObject root = com.google.gson.JsonParser
                    .parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
            if (root.has("ignored_mobs")) {
                for (com.google.gson.JsonElement e : root.getAsJsonArray("ignored_mobs")) {
                    IGNORED_MOB_NAMES.add(e.getAsString());
                }
            }
        } catch (java.io.IOException | RuntimeException e) {
            // absent or malformed list = upstream default empty ignored-mobs config
        }
    }

    private static void loadEggs() {
        EGG_IDS.clear();
        for (var entry : SlimefunData.items.entrySet()) {
            if (!entry.getKey().startsWith(EGG_PREFIX)) {
                continue;
            }
            var definition = entry.getValue().getAsJsonObject();
            if (definition.has("release")) {
                EGG_IDS.put(definition.get("release").getAsString().toLowerCase(),
                        entry.getKey());
            }
        }
    }

    private static InteractionResult fireCannon(
            Player player, Level level, net.minecraft.world.InteractionHand hand) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)
                || !CANNON_ID.equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
            return InteractionResult.PASS;
        }
        if (SlimefunItems.disabledFor(level.getServer(), CANNON_ID)
                || !Researches.isUnlocked(player, CANNON_ID)) {
            return InteractionResult.FAIL;
        }

        ItemStack pellet = findPellet(player);
        if (!player.isCreative()) {
            if (pellet == null) {
                return InteractionResult.FAIL;
            }
            pellet.shrink(1);
        }

        if (level instanceof ServerLevel serverLevel) {
            // Match upstream MobCannon: a Mob Caging Pellet is ammunition for
            // a snowball launched from the player's aim direction.
            Snowball projectile = new Snowball(serverLevel, serverPlayer,
                    new ItemStack(Items.SNOWBALL));
            projectile.shootFromRotation(serverPlayer, serverPlayer.getXRot(),
                    serverPlayer.getYRot(), 0.0f, 1.5f, 1.0f);
            serverLevel.addFreshEntity(projectile);
            serverLevel.playSound(null, serverPlayer.blockPosition(),
                    net.minecraft.sounds.SoundEvents.SNOWBALL_THROW,
                    net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 0.8f);

            HitTarget target = aimedTarget(serverPlayer, serverLevel);
            if (target != null && canCapture(target.entity())) {
                ItemStack egg = makeEgg(target.entity(), target.eggId());
                if (!egg.isEmpty()) {
                    // Upstream's default mob-eggs-to-inventory option is false:
                    // by default the egg drops where the captured mob stood.
                    if (serverLevel.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(
                            serverLevel, target.position().x, target.position().y,
                            target.position().z, egg))) {
                        target.entity().discard();
                    }
                }
            }
        }
        return InteractionResult.CONSUME;
    }

    private static ItemStack findPellet(Player player) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (PELLET_ID.equals(SlimefunItems.idOf(stack))) {
                return stack;
            }
        }
        return null;
    }

    private record HitTarget(LivingEntity entity, String eggId, Vec3 position) {}

    /** Selects the closest supported living entity hit before the first block. */
    private static HitTarget aimedTarget(ServerPlayer player, ServerLevel level) {
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(RANGE));
        BlockHitResult blockHit = level.clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double maxDistance = blockHit.getType() == HitResult.Type.BLOCK
                ? start.distanceTo(blockHit.getLocation()) : RANGE;
        AABB search = player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1.0);
        HitTarget closest = null;
        double closestDistance = maxDistance;

        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, search,
                candidate -> candidate != player && candidate.isAlive())) {
            String mobId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
            String eggId = EGG_IDS.get(mobId);
            if (eggId == null || SlimefunItems.get(eggId) == null
                    || SlimefunItems.disabledFor(level.getServer(), eggId)) {
                continue;
            }
            var intersection = entity.getBoundingBox().inflate(0.3).clip(start, end);
            if (intersection.isEmpty()) {
                continue;
            }
            double distance = start.distanceTo(intersection.get());
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = new HitTarget(entity, eggId, entity.position());
            }
        }
        return closest;
    }

    /** Names that can never be captured, mirroring upstream config
        "options.ignored-mobs" (color codes stripped upstream; our comparison is
        case-insensitive on the plain text). Populated from the pack-level
        "ignored_mobs" array in mobcapturer.json. */
    private static final java.util.List<String> IGNORED_MOB_NAMES = new java.util.ArrayList<>();

    public static void setIgnoredMobNames(java.util.List<String> names) {
        IGNORED_MOB_NAMES.clear();
        IGNORED_MOB_NAMES.addAll(names);
    }

    private static boolean canCapture(LivingEntity entity) {
        // Player entities are excluded by the LivingEntity type check in the
        // caller's supported egg mapping (no player egg is declared).
        // Upstream default capture-named-mobs=true allows named mobs; names on
        // the ignored-mobs list are still protected (checked case-insensitively,
        // colors already absent from plain-text custom names).
        if (entity.hasCustomName() && entity.getCustomName() != null) {
            String plainName = entity.getCustomName().getString();
            for (String ignored : IGNORED_MOB_NAMES) {
                if (ignored.equalsIgnoreCase(plainName)) {
                    return false;
                }
            }
        }
        return entity.isAlive() && EGG_IDS.containsKey(
                BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath());
    }

    private static ItemStack makeEgg(LivingEntity entity, String eggId) {
        ItemStack egg;
        try {
            egg = SlimefunItems.stack(eggId);
        } catch (IllegalArgumentException missingDefinition) {
            return ItemStack.EMPTY;
        }
        CompoundTag itemData = egg.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag();
        TagValueOutput output = TagValueOutput.createWithContext(
                ProblemReporter.DISCARDING, entity.registryAccess());
        entity.saveWithoutId(output);
        CompoundTag mobData = output.buildResult();
        mobData.putString("id", BuiltInRegistries.ENTITY_TYPE
                .getKey(entity.getType()).toString());
        itemData.put(CAPTURE_DATA_KEY, mobData);
        egg.set(DataComponents.CUSTOM_DATA, CustomData.of(itemData));
        return egg;
    }

    private static InteractionResult releaseEgg(
            Player player, Level level, net.minecraft.world.InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)
                || !(player instanceof ServerPlayer)) {
            return InteractionResult.PASS;
        }
        ItemStack egg = player.getItemInHand(hand);
        String eggId = SlimefunItems.idOf(egg);
        if (eggId == null || !eggId.startsWith(EGG_PREFIX)) {
            return InteractionResult.PASS;
        }
        CustomData customData = egg.get(DataComponents.CUSTOM_DATA);
        if (customData == null || !customData.copyTag().contains(CAPTURE_DATA_KEY)) {
            // Legacy/static Mob Eggs keep the generic port's release behavior.
            return InteractionResult.PASS;
        }
        if (SlimefunItems.disabledFor(level.getServer(), eggId)
                || !Researches.isUnlocked(player, eggId)) {
            return InteractionResult.FAIL;
        }

        CompoundTag itemData = customData.copyTag();
        CompoundTag savedMob = itemData.getCompound(CAPTURE_DATA_KEY).orElse(null);
        if (savedMob == null || !savedMob.contains("id")) {
            return InteractionResult.FAIL;
        }
        Identifier typeId = Identifier.tryParse(savedMob.getStringOr("id", ""));
        var type = com.slimefun.fabric.EntityLookup.byId(typeId);
        if (type == null) {
            return InteractionResult.FAIL;
        }

        BlockPos spawnPos = hit.getBlockPos().relative(hit.getDirection());
        var entity = type.create(serverLevel, EntitySpawnReason.LOAD);
        if (!(entity instanceof LivingEntity)) {
            if (entity != null) {
                entity.discard();
            }
            return InteractionResult.FAIL;
        }
        entity.load(TagValueInput.create(
                ProblemReporter.DISCARDING, entity.registryAccess(), savedMob));
        entity.snapTo(spawnPos.getX() + 0.5, spawnPos.getY(),
                spawnPos.getZ() + 0.5, entity.getYRot(), entity.getXRot());
        if (!serverLevel.addFreshEntity(entity)) {
            return InteractionResult.FAIL;
        }
        egg.shrink(1);
        return InteractionResult.CONSUME;
    }
}
