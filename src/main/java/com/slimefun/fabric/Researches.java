package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Slimefun researches extracted from {@code ResearchSetup}; gate items by id. */
public final class Researches {

    public record Research(String key, int id, String name, int cost, List<String> items) {}

    private static final Map<String, Research> BY_KEY = new HashMap<>();
    private static final Map<String, Research> BY_ITEM = new HashMap<>();

    public static void init() {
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
     * completes after 5s with progress messages (creative skips the delay). */
    private record PendingResearch(String key, String name, int ticksLeft) {}

    private static final Map<java.util.UUID, PendingResearch> PENDING = new HashMap<>();
    private static final int[] PROGRESS = {23, 44, 57, 92};

    /** Attempts to unlock a research, spending XP levels. */
    public static boolean tryUnlock(ServerPlayer player, Research r) {
        if (isUnlocked(player, r)) {
            return true;
        }
        if (player.experienceLevel < r.cost()) {
            player.sendSystemMessage(Component.literal(
                    "You need " + r.cost() + " experience levels to research: " + r.name()));
            return false;
        }
        player.giveExperienceLevels(-r.cost());
        if (player.isCreative()) {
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
        launchResearchFirework(player);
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
