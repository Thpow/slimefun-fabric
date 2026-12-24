package com.slimefun.fabric;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Upstream Galactifun knowledge levels: per-player per-world tiers
 *  (NONE/BASIC/ADVANCED) gating how much planet info the world selector shows.
 *  Planetary Analyzer scans the CURRENT world, the Observatory a nearby one;
 *  both complete after 30 real-time minutes (upstream Scheduler.run 30*60*20).
 *  Rocket travel to a NONE-knowledge world bumps it to BASIC.
 *  Deviation: the observatory is a single block here rather than upstream's
 *  multiblock structure. */
public final class GalactifunKnowledge {

    public enum Level2 { NONE, BASIC, ADVANCED }

    private static final Map<UUID, Map<String, String>> KNOWLEDGE = new ConcurrentHashMap<>();
    /** Active scans: key player+world -> completion epoch millis. */
    private static final Map<String, Long> SCANS = new ConcurrentHashMap<>();
    private static final long SCAN_MILLIS = 30L * 60L * 1000L;

    private GalactifunKnowledge() {}

    public static String levelOf(UUID player, String planetId) {
        return KNOWLEDGE.getOrDefault(player, Map.of()).getOrDefault(planetId, "NONE");
    }

    public static void set(UUID player, String planetId, String level) {
        KNOWLEDGE.computeIfAbsent(player, k -> new ConcurrentHashMap<>()).put(planetId, level);
        save();
    }

    /** Bump NONE to BASIC (upstream Rocket: landing on an unknown world teaches it). */
    public static void bumpBasic(UUID player, String planetId) {
        if ("NONE".equals(levelOf(player, planetId))) {
            set(player, planetId, "BASIC");
        }
    }

    /** Upstream PlanetaryAnalyzer block use: scan the world the player stands on. */
    public static void analyze(ServerPlayer player, GalactifunSpace.Planet planet) {
        String scanKey = player.getUUID() + ";" + planet.id();
        if (SCANS.containsKey(scanKey)) {
            player.sendSystemMessage(Component.literal("Already analyzing!"));
            return;
        }
        player.sendSystemMessage(Component.literal("Analyzing planet " + planet.display()));
        SCANS.put(scanKey, System.currentTimeMillis() + SCAN_MILLIS);
    }

    /** Kilometers per light year, matching upstream Util.KM_PER_LY. */
    private static final double KM_PER_LY = 9.461e12;

    /** Upstream Observatory: the selector skips worlds already at ADVANCED
     *  knowledge and only offers planetary worlds within 0.25 light-years of the
     *  current one (upstream Orbit distances are normalized to light-years; our
     *  orbit chain stores kilometers, converted here). The scan itself matches
     *  upstream exactly: 30 real minutes to BASIC knowledge. */
    public static void observe(ServerPlayer player, GalactifunSpace.Planet current) {
        net.minecraft.world.SimpleContainer icons = new net.minecraft.world.SimpleContainer(27);
        List<GalactifunSpace.Planet> entries = new ArrayList<>();
        int slot = 0;
        long now = System.currentTimeMillis();
        for (GalactifunSpace.Planet planet : GalactifunSpace.PLANETS) {
            if (planet.id().equals(current.id()) || planet.id().equals("earth")) {
                continue;
            }
            if ("ADVANCED".equals(levelOf(player.getUUID(), planet.id()))) {
                continue;
            }
            double distanceLy = GalactifunSpace.distanceBetween(current, planet, now) / KM_PER_LY;
            if (distanceLy > 0.25) {
                continue;
            }
            entries.add(planet);
            ItemStack icon = new ItemStack(planet.icon());
            icon.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    Component.literal(planet.display()));
            icon.set(net.minecraft.core.component.DataComponents.LORE,
                    new net.minecraft.world.item.component.ItemLore(List.of(
                            Component.literal("Knowledge: " + levelOf(player.getUUID(), planet.id())))));
            icons.setItem(slot++, icon);
            if (slot >= 27) {
                break;
            }
        }
        player.openMenu(new net.minecraft.world.SimpleMenuProvider((containerId, inventory, p) ->
                new net.minecraft.world.inventory.ChestMenu(
                        net.minecraft.world.inventory.MenuType.GENERIC_9x3, containerId, inventory, icons, 3) {
                    @Override
                    public void clicked(int slotId, int button, net.minecraft.world.inventory.ContainerInput type,
                            net.minecraft.world.entity.player.Player clicker) {
                        if (slotId >= 0 && slotId < entries.size() && clicker instanceof ServerPlayer sp) {
                            GalactifunSpace.Planet target = entries.get(slotId);
                            sp.closeContainer();
                            String scanKey = sp.getUUID() + ";" + target.id();
                            if (SCANS.containsKey(scanKey)) {
                                sp.sendSystemMessage(Component.literal("Already observing!"));
                                return;
                            }
                            sp.sendSystemMessage(Component.literal("Observing planet " + target.display()));
                            SCANS.put(scanKey, System.currentTimeMillis() + SCAN_MILLIS);
                            return;
                        }
                        if (slotId < 27) {
                            return;
                        }
                        super.clicked(slotId, button, type, clicker);
                    }
                }, com.slimefun.fabric.ComputerGui.windowTitle("Observe Planet", "guide", 3)));
    }

    /** Server tick: complete due scans. Package-visible for tests. */
    public static void tick() {
        long now = System.currentTimeMillis();
        List<String> done = new ArrayList<>();
        for (Map.Entry<String, Long> scan : SCANS.entrySet()) {
            if (scan.getValue() <= now) {
                String[] parts = scan.getKey().split(";", 2);
                set(UUID.fromString(parts[0]), parts[1], "BASIC");
                done.add(scan.getKey());
            }
        }
        done.forEach(SCANS::remove);
    }

    /** Test hook: force-complete all scans without waiting 30 minutes. */
    public static void debugCompleteScans() {
        for (String key : new ArrayList<>(SCANS.keySet())) {
            SCANS.put(key, 0L);
        }
    }

    public static boolean scanActive(UUID player, String planetId) {
        return SCANS.containsKey(player + ";" + planetId);
    }

    // ---- persistence: config/slimefun/gf_knowledge.json ----

    private static Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                .resolve("slimefun").resolve("gf_knowledge.json");
    }

    public static void load() {
        try {
            Path f = file();
            if (!Files.isRegularFile(f)) {
                return;
            }
            JsonObject root = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            for (var entry : root.entrySet()) {
                UUID player = UUID.fromString(entry.getKey());
                Map<String, String> worlds = new ConcurrentHashMap<>();
                for (var w : entry.getValue().getAsJsonObject().entrySet()) {
                    worlds.put(w.getKey(), w.getValue().getAsString());
                }
                KNOWLEDGE.put(player, worlds);
            }
        } catch (IOException | RuntimeException e) {
            SlimefunMod.LOGGER.warn("failed to load gf knowledge", e);
        }
    }

    private static void save() {
        try {
            JsonObject root = new JsonObject();
            for (var entry : KNOWLEDGE.entrySet()) {
                JsonObject worlds = new JsonObject();
                for (var w : entry.getValue().entrySet()) {
                    worlds.addProperty(w.getKey(), w.getValue());
                }
                root.add(entry.getKey().toString(), worlds);
            }
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, root.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            SlimefunMod.LOGGER.warn("failed to save gf knowledge", e);
        }
    }
}
