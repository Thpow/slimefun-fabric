package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Exact-match presentation migration for worlds saved before Slimetech New
 * Horizons. The generated table records only canonical pre-SNH names/lore that
 * changed, so a stack is rewritten only when its whole displayed field is still
 * exactly that old canonical value. Player renames and state-bearing lore that
 * differs in any line are deliberately preserved.
 */
public final class LegacyCompat {

    private record Presentation(Component name, List<Component> lore) {}

    private static final Map<String, Presentation> PRESENTATIONS = new HashMap<>();
    private static JsonObject json;
    private static boolean loaded;

    private LegacyCompat() {}

    public static synchronized void init() {
        if (loaded) {
            return;
        }
        var stream = LegacyCompat.class.getResourceAsStream(
                "/slimefun/horizons/legacy_main_presentation.json");
        if (stream == null) {
            throw new IllegalStateException("Missing horizons/legacy_main_presentation.json");
        }
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            json = JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not read legacy_main_presentation.json", e);
        }
        for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("items").entrySet()) {
            JsonObject legacy = entry.getValue().getAsJsonObject();
            Component name = null;
            if (legacy.has("name") && !legacy.get("name").isJsonNull()) {
                name = SlimefunItems.styled(legacy.getAsJsonObject("name"));
            }
            List<Component> lore = new ArrayList<>();
            if (legacy.has("lore")) {
                for (JsonElement line : legacy.getAsJsonArray("lore")) {
                    lore.add(SlimefunItems.styled(line.getAsJsonObject()));
                }
            }
            PRESENTATIONS.put(entry.getKey(), new Presentation(name, List.copyOf(lore)));
        }
        loaded = true;
    }

    /** Normalizes deterministic cosmetics and exact-match legacy presentation. */
    public static boolean normalizeStack(ItemStack stack) {
        init();
        String id = SlimefunItems.idOf(stack);
        if (id == null) {
            return false;
        }
        boolean changed = false;
        SlimefunItems.SfItem def = SlimefunItems.get(id);
        Presentation legacy = PRESENTATIONS.get(id);
        if (def != null && legacy != null) {
            Component currentName = stack.get(DataComponents.CUSTOM_NAME);
            if (Objects.equals(currentName, legacy.name())
                    && !Objects.equals(currentName, def.name())) {
                if (def.name() == null) {
                    stack.remove(DataComponents.CUSTOM_NAME);
                } else {
                    stack.set(DataComponents.CUSTOM_NAME, def.name());
                }
                changed = true;
            }

            ItemLore currentLoreComponent = stack.get(DataComponents.LORE);
            List<Component> currentLore = currentLoreComponent == null
                    ? List.of() : currentLoreComponent.lines();
            if (currentLore.equals(legacy.lore()) && !currentLore.equals(def.lore())) {
                if (def.lore().isEmpty()) {
                    stack.remove(DataComponents.LORE);
                } else {
                    stack.set(DataComponents.LORE, new ItemLore(def.lore()));
                }
                changed = true;
            }
        }
        changed |= com.slimefun.fabric.horizons.Visuals.normalizeCosmetics(stack);
        return changed;
    }

    /** DataLint validation for the generated migration table. */
    public static List<String> validate() {
        init();
        List<String> issues = new ArrayList<>();
        if (!"main".equals(json.get("sourceRef").getAsString())) {
            issues.add("sourceRef must be the fixed compatibility baseline 'main'");
        }
        if (PRESENTATIONS.isEmpty()) {
            issues.add("items table is empty");
        }
        for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("items").entrySet()) {
            String id = entry.getKey();
            if (SlimefunItems.get(id) == null) {
                issues.add(id + ": unknown current item");
                continue;
            }
            JsonObject legacy = entry.getValue().getAsJsonObject();
            if (!legacy.has("name") && !legacy.has("lore")) {
                issues.add(id + ": entry changes neither name nor lore");
            }
            if (legacy.has("lore") && !legacy.get("lore").isJsonArray()) {
                issues.add(id + ": lore must be an array");
            }
        }
        return issues;
    }
}
