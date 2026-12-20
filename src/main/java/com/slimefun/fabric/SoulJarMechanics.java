package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Soul Jar soul accumulation, kept separate from the generic jar-filling and
 * spawner setup paths in {@link Mechanics}.
 *
 * <p>Each matching player kill contributes one soul to one matching jar.
 * Soul counts are stored on the item stack, so they survive inventory moves
 * and saves without using server-only player storage.
 */
public final class SoulJarMechanics implements ModInitializer {

    private record Jar(String itemId, String filledId) {}
    private record PendingSpawner(Level level, BlockPos pos, EntityType<?> entity, long dueTick) {}

    private static final Map<EntityType<?>, Jar> JARS = new HashMap<>();
    private static final Map<UUID, Integer> PENDING_SLOTS = new HashMap<>();
    private static final List<PendingSpawner> PENDING_SPAWNERS = new ArrayList<>();
    private static final String SOULS_PREFIX = "Infused Souls: ";
    private static final int DEFAULT_SOULS_PER_KILL = 1;
    private static final int DEFAULT_SOULS_REQUIRED = 128;
    private static int soulsPerKill = DEFAULT_SOULS_PER_KILL;
    private static int soulsRequired = DEFAULT_SOULS_REQUIRED;

    @Override
    public void onInitialize() {
        loadDefinitions();
        ServerLivingEntityEvents.ALLOW_DEATH.register(SoulJarMechanics::beforeDeath);
        ServerLivingEntityEvents.AFTER_DEATH.register(SoulJarMechanics::onDeath);
        UseBlockCallback.EVENT.register(SoulJarMechanics::onUseBlock);
        ServerTickEvents.END_SERVER_TICK.register(SoulJarMechanics::tickSpawners);
    }

    private static void loadDefinitions() {
        JARS.clear();
        soulsPerKill = DEFAULT_SOULS_PER_KILL;
        soulsRequired = DEFAULT_SOULS_REQUIRED;
        try (var in = SoulJarMechanics.class.getResourceAsStream(
                "/slimefun/addons/souljars.json")) {
            if (in == null) {
                SlimefunMod.LOGGER.warn("SoulJars definitions were not found.");
                return;
            }
            JsonObject root = com.google.gson.JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            if (root.has("soul_jar_progression")) {
                JsonObject progression = root.getAsJsonObject("soul_jar_progression");
                soulsPerKill = Math.max(1, progression.has("souls_per_kill")
                        ? progression.get("souls_per_kill").getAsInt()
                        : DEFAULT_SOULS_PER_KILL);
                soulsRequired = Math.max(1, progression.has("souls_required")
                        ? progression.get("souls_required").getAsInt()
                        : DEFAULT_SOULS_REQUIRED);
            }
            for (Map.Entry<String, JsonElement> entry
                    : root.getAsJsonObject("items").entrySet()) {
                JsonObject item = entry.getValue().getAsJsonObject();
                if (!item.has("soul_jar_souls")) {
                    continue;
                }
                JsonObject definition = item.getAsJsonObject("soul_jar_souls");
                EntityType<?> mob = BuiltInRegistries.ENTITY_TYPE.getValue(
                        Identifier.withDefaultNamespace(
                                definition.get("mob").getAsString().toLowerCase()));
                if (mob != null && definition.has("filled")) {
                    JARS.put(mob, new Jar(entry.getKey(),
                            definition.get("filled").getAsString()));
                }
            }
        } catch (java.io.IOException | IllegalStateException exception) {
            SlimefunMod.LOGGER.warn("Failed to load SoulJars definitions.", exception);
        }
    }

    private static boolean beforeDeath(
            LivingEntity entity, net.minecraft.world.damagesource.DamageSource source,
            float damageAmount) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            return true;
        }
        Jar jar = JARS.get(entity.getType());
        if (jar == null) {
            return true;
        }

        int matchingSlot = -1;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            String id = SlimefunItems.idOf(player.getInventory().getItem(slot));
            if (matchingSlot < 0 && jar.itemId().equals(id)) {
                matchingSlot = slot;
            }
        }
        if (matchingSlot >= 0) {
            PENDING_SLOTS.put(entity.getUUID(), matchingSlot);
        } else {
            PENDING_SLOTS.remove(entity.getUUID());
        }
        return true;
    }

    private static void onDeath(
            LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        Integer slot = PENDING_SLOTS.remove(entity.getUUID());
        if (slot == null || !(source.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Jar jar = JARS.get(entity.getType());
        if (jar == null || slot < 0 || slot >= player.getInventory().getContainerSize()) {
            return;
        }

        ItemStack stack = player.getInventory().getItem(slot);
        if (!jar.itemId().equals(SlimefunItems.idOf(stack))) {
            return;
        }

        // Split off one jar so a stack of jars does not share one
        // progression counter.
        ItemStack progressing = stack.copyWithCount(1);
        stack.shrink(1);
        int souls = currentSouls(progressing) + soulsPerKill;
        if (souls >= soulsRequired) {
            progressing = SlimefunItems.stack(jar.filledId());
        } else {
            setLore(progressing, souls);
        }
        if (!player.getInventory().add(progressing)) {
            player.drop(progressing, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    private static int currentSouls(ItemStack stack) {
        for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (!text.startsWith(SOULS_PREFIX)) {
                continue;
            }
            try {
                return Math.max(1, Integer.parseInt(text.substring(SOULS_PREFIX.length()).trim()));
            } catch (NumberFormatException ignored) {
                return 1;
            }
        }
        return 1;
    }

    private static void setLore(ItemStack stack, int souls) {
        Style label = Style.EMPTY.withItalic(false)
                .withColor(TextColor.fromRgb(0xAAAAAA));
        Style value = Style.EMPTY.withItalic(false)
                .withColor(TextColor.fromRgb(0xFFFF55));
        List<Component> lines = new ArrayList<>(
                stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lines.removeIf(line -> line.getString().startsWith(SOULS_PREFIX));
        lines.add(Component.literal(SOULS_PREFIX).setStyle(label)
                .append(Component.literal(Integer.toString(souls)).setStyle(value)));
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    /**
     * Repaired Soul Jar spawners use a per-mob Slimefun id, preserving the
     * entity type through crafting. Apply that type after vanilla places the
     * spawner block, mirroring SF4's RepairedSpawner placement handler.
     */
    private static InteractionResult onUseBlock(
            net.minecraft.world.entity.player.Player player, Level level,
            net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.PASS;
        }
        String id = SlimefunItems.idOf(player.getItemInHand(hand));
        String prefix = "SOULJAR_REPAIRED_";
        String suffix = "_SPAWNER";
        if (id == null || !id.startsWith(prefix) || !id.endsWith(suffix)) {
            return InteractionResult.PASS;
        }
        String mob = id.substring(prefix.length(), id.length() - suffix.length())
                .toLowerCase();
        EntityType<?> entity = BuiltInRegistries.ENTITY_TYPE.getValue(
                Identifier.withDefaultNamespace(mob));
        if (entity == null) {
            return InteractionResult.PASS;
        }
        BlockPos clicked = hit.getBlockPos();
        BlockPos placement = level.getBlockState(clicked).canBeReplaced()
                ? clicked.immutable()
                : clicked.relative(hit.getDirection()).immutable();
        if (level.getBlockState(placement).is(Blocks.SPAWNER)) {
            return InteractionResult.PASS;
        }
        PENDING_SPAWNERS.add(new PendingSpawner(level, placement, entity,
                level.getServer().getTickCount() + 1));
        return InteractionResult.PASS;
    }

    private static void tickSpawners(net.minecraft.server.MinecraftServer server) {
        for (PendingSpawner pending : new ArrayList<>(PENDING_SPAWNERS)) {
            if (server.getTickCount() < pending.dueTick()) {
                continue;
            }
            BlockPos pos = pending.pos();
            if (pending.level().getBlockState(pos).is(Blocks.SPAWNER)
                    && pending.level().getBlockEntity(pos) instanceof SpawnerBlockEntity spawner) {
                spawner.setEntityId(pending.entity(), pending.level().getRandom());
                spawner.setChanged();
            }
            PENDING_SPAWNERS.remove(pending);
        }
    }
}
