package com.slimefun.fabric;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Slimefun researches extracted from {@code ResearchSetup}; gate items by id. */
public final class Researches {

    public record Research(String key, int id, String name, int cost, List<String> items) {}

    /** Upstream config.yml {@code researches.*}. */
    public record Settings(boolean freeInCreativeMode, boolean enableFireworks,
            boolean disableLearningAnimation) {}

    public static Settings settings = new Settings(true, true, false);

    private static final Map<String, Research> BY_KEY = new HashMap<>();
    private static final Map<String, Research> BY_ITEM = new HashMap<>();

    public static void init() {
        loadSettings(FabricLoader.getInstance().getConfigDir()
                .resolve("slimefun").resolve("researches.json"));
        for (JsonElement el : SlimefunData.researches) {
            JsonObject r = el.getAsJsonObject();
            List<String> items = new ArrayList<>();
            for (JsonElement it : r.getAsJsonArray("items")) {
                items.add(it.getAsString());
            }
            Research research = new Research(
                    r.get("key").getAsString(),
                    r.get("id").getAsInt(),
                    r.get("name").getAsString(),
                    r.get("cost").getAsInt(),
                    items);
            BY_KEY.put(research.key(), research);
            for (String item : items) {
                BY_ITEM.put(item, research);
            }
        }
    }

    /** Reads the research settings, writing the defaults if the file is missing. */
    public static void loadSettings(Path file) {
        try {
            if (Files.isRegularFile(file)) {
                JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                settings = new Settings(
                        flag(root, "free-in-creative-mode", true),
                        flag(root, "enable-fireworks", true),
                        flag(root, "disable-learning-animation", false));
                return;
            }
            settings = new Settings(true, true, false);
            JsonObject root = new JsonObject();
            root.addProperty("free-in-creative-mode", settings.freeInCreativeMode());
            root.addProperty("enable-fireworks", settings.enableFireworks());
            root.addProperty("disable-learning-animation", settings.disableLearningAnimation());
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(root));
        } catch (IOException | RuntimeException e) {
            SlimefunMod.LOGGER.warn("Failed to load {}", file, e);
        }
    }

    private static boolean flag(JsonObject root, String key, boolean fallback) {
        return root.get(key) instanceof JsonPrimitive value && value.isBoolean()
                ? value.getAsBoolean() : fallback;
    }

    /** @return the research gating this item, or null if freely usable. */
    public static Research ofItem(String sfId) {
        return sfId == null ? null : BY_ITEM.get(sfId);
    }

    public static java.util.Collection<Research> all() {
        return BY_KEY.values();
    }

    /** Grants every research — used by tests and the /sf research all command. */
    public static void unlockAll(net.minecraft.world.entity.player.Player player) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        for (Research r : BY_KEY.values()) {
            storage.unlock(player.getUUID(), r.key());
        }
    }

    public static boolean isUnlocked(net.minecraft.world.entity.player.Player player, String sfId) {
        Research r = ofItem(sfId);
        if (r == null) {
            return true;
        }
        return SlimefunStorage.get(player.level().getServer()).isUnlocked(player.getUUID(), r.key());
    }

    public static boolean isUnlocked(net.minecraft.world.entity.player.Player player, Research r) {
        return SlimefunStorage.get(player.level().getServer()).isUnlocked(player.getUUID(), r.key());
    }

    /** SF4 PlayerResearchTask: levels are deducted up front, the research
     * completes after 5s with progress messages (free creative research and a
     * disabled learning animation skip the delay). */
    private record PendingResearch(String key, String name, int ticksLeft) {}

    private static final Map<java.util.UUID, PendingResearch> PENDING = new HashMap<>();
    private static final int[] PROGRESS = {23, 44, 57, 92};

    /** Attempts to unlock a research, spending XP levels. Ignored while the
     * player is already researching. */
    public static boolean tryUnlock(ServerPlayer player, Research r) {
        if (PENDING.containsKey(player.getUUID())) {
            return false;
        }
        if (isUnlocked(player, r)) {
            return true;
        }
        boolean free = player.isCreative() && settings.freeInCreativeMode();
        if (!free && player.experienceLevel < r.cost()) {
            player.sendSystemMessage(Component.literal(
                    "You need " + r.cost() + " experience levels to research: " + r.name()));
            return false;
        }
        if (!free) {
            player.giveExperienceLevels(-r.cost());
        }
        if (free || settings.disableLearningAnimation()) {
            finish(player, r.key(), r.name());
            return true;
        }
        PENDING.put(player.getUUID(), new PendingResearch(r.key(), r.name(), 100));
        player.sendOverlayMessage(Component.literal(
                "Started research: " + r.name() + " - 0%"));
        return true;
    }

    public static void register() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(
                server -> {
            if (PENDING.isEmpty()) {
                return;
            }
            for (var it = PENDING.entrySet().iterator(); it.hasNext();) {
                var e = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p == null) {
                    it.remove();
                    continue;
                }
                PendingResearch pd = e.getValue();
                int left = pd.ticksLeft() - 1;
                // Progress messages at 1s intervals (SF4 RESEARCH_PROGRESS).
                for (int i = 0; i < PROGRESS.length; i++) {
                    if (left == (PROGRESS.length - i) * 20) {
                        p.sendOverlayMessage(Component.literal(
                                "Researching: " + pd.name() + " - " + PROGRESS[i] + "%"));
                    }
                }
                if (left <= 0) {
                    it.remove();
                    finish(p, pd.key(), pd.name());
                } else {
                    e.setValue(new PendingResearch(pd.key(), pd.name(), left));
                }
            }
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> PENDING.remove(handler.player.getUUID()));
    }

    private static void finish(ServerPlayer player, String key, String name) {
        SlimefunStorage.get(player.level().getServer()).unlock(player.getUUID(), key);
        player.sendSystemMessage(Component.literal("Researched: " + name));
        if (settings.enableFireworks()) {
            launchResearchFirework(player);
        }
    }

    /** SF4's cosmetic research firework — tagged so it explodes harmlessly. */
    public static void launchResearchFirework(ServerPlayer player) {
        var level = player.level();
        var rand = level.getRandom();
        int color = net.minecraft.world.item.DyeColor.byId(rand.nextInt(16)).getFireworkColor();
        var explosion = new net.minecraft.world.item.component.FireworkExplosion(
                net.minecraft.world.item.component.FireworkExplosion.Shape.SMALL_BALL,
                it.unimi.dsi.fastutil.ints.IntList.of(color),
                it.unimi.dsi.fastutil.ints.IntList.of(), false, false);
        var rocket = new net.minecraft.world.item.ItemStack(
                net.minecraft.world.item.Items.FIREWORK_ROCKET);
        rocket.set(net.minecraft.core.component.DataComponents.FIREWORKS,
                new net.minecraft.world.item.component.Fireworks(1, java.util.List.of(explosion)));
        var entity = new net.minecraft.world.entity.projectile.FireworkRocketEntity(
                level, player, player.getX(), player.getY() + 0.5, player.getZ(), rocket);
        entity.addTag("slimefun_research");
        level.addFreshEntity(entity);
    }
}
