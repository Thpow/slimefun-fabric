package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * SoulJars kill capture and soul accumulation.
 *
 * Upstream behavior: a matching typed jar in the killer's inventory gains one
 * soul per kill and becomes its filled variant at the configured threshold.
 * If no typed jar exists, one empty Soul Jar is consumed and the matching
 * one-soul jar drops at the mob instead.
 */
public final class SoulJarMechanics implements ModInitializer {

    private record Jar(String itemId, String filledId) {}

    private static final Map<EntityType<?>, Jar> JARS = new HashMap<>();
    private static final String SOULS_PREFIX = "Infused Souls: ";
    private static final int DEFAULT_SOULS_PER_KILL = 1;
    private static final int DEFAULT_SOULS_REQUIRED = 128;
    private static int soulsPerKill = DEFAULT_SOULS_PER_KILL;
    private static int soulsRequired = DEFAULT_SOULS_REQUIRED;

    @Override
    public void onInitialize() {
        loadDefinitions();
        ServerLivingEntityEvents.AFTER_DEATH.register(SoulJarMechanics::onDeath);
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
                EntityType<?> mob = EntityLookup.byId(definition.get("mob").getAsString());
                if (mob != null && definition.has("filled")) {
                    JARS.put(mob, new Jar(entry.getKey(),
                            definition.get("filled").getAsString()));
                }
            }
        } catch (java.io.IOException | IllegalStateException exception) {
            SlimefunMod.LOGGER.warn("Failed to load SoulJars definitions.", exception);
        }
    }

    private static void onDeath(
            LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        if (!(entity.getKillCredit() instanceof ServerPlayer player)) {
            return;
        }
        Jar jar = JARS.get(entity.getType());
        if (jar == null) {
            return;
        }

        int containerSize = player.getInventory().getContainerSize();
        for (int slot = 0; slot < containerSize; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (jar.itemId().equals(SlimefunItems.idOf(stack))) {
                progressJar(player, slot, jar);
                return;
            }
        }

        for (int slot = 0; slot < containerSize; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!"SOUL_JAR".equals(SlimefunItems.idOf(stack))) {
                continue;
            }
            stack.shrink(1);
            ItemStack newJar = SlimefunItems.stack(jar.itemId());
            if (entity.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                entity.spawnAtLocation(serverLevel, newJar);
            }
            return;
        }
    }

    private static void progressJar(ServerPlayer player, int slot, Jar jar) {
        ItemStack stack = player.getInventory().getItem(slot);
        if (!jar.itemId().equals(SlimefunItems.idOf(stack))) {
            return;
        }

        // Split off one jar so a stack of jars does not share one counter.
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
        java.util.List<Component> lines = new java.util.ArrayList<>(
                stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lines.removeIf(line -> line.getString().startsWith(SOULS_PREFIX));
        lines.add(Component.literal(SOULS_PREFIX).setStyle(label)
                .append(Component.literal(Integer.toString(souls)).setStyle(value)));
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }
}
