package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Upstream-extracted SlimeTinker material/trait metadata. */
public final class TinkerMaterials {

    public record MaterialInfo(int color, Map<String, String> traits) {}
    public record TraitInfo(String name, java.util.List<String> lore) {}

    private static final Map<String, MaterialInfo> MATERIALS = new HashMap<>();
    private static final Map<String, TraitInfo> TRAITS = new HashMap<>();

    static {
        try (var in = TinkerMaterials.class.getResourceAsStream("/slimefun/tinker_materials.json")) {
            if (in == null) {
                throw new IllegalStateException("missing slimefun/tinker_materials.json");
            }
            JsonObject root = com.google.gson.JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("materials").entrySet()) {
                JsonObject obj = entry.getValue().getAsJsonObject();
                Map<String, String> traits = new HashMap<>();
                for (Map.Entry<String, JsonElement> trait : obj.getAsJsonObject("traits").entrySet()) {
                    if (!trait.getValue().isJsonNull()) {
                        traits.put(trait.getKey(), trait.getValue().getAsString());
                    }
                }
                MATERIALS.put(entry.getKey(), new MaterialInfo(
                        Integer.parseInt(obj.get("color").getAsString().substring(1), 16), traits));
            }
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("traits").entrySet()) {
                JsonObject obj = entry.getValue().getAsJsonObject();
                java.util.List<String> lore = new java.util.ArrayList<>();
                for (JsonElement line : obj.getAsJsonArray("lore")) {
                    lore.add(line.getAsString());
                }
                TRAITS.put(entry.getKey(), new TraitInfo(obj.get("name").getAsString(), lore));
            }
        } catch (java.io.IOException | IllegalStateException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private TinkerMaterials() {}

    public static MaterialInfo materialInfo(String id) {
        return MATERIALS.get(id);
    }

    public static boolean isMaterial(String id) {
        return MATERIALS.containsKey(id);
    }

    public static int color(String id) {
        MaterialInfo info = MATERIALS.get(id);
        return info != null ? info.color() : 0xFFFFFF;
    }

    public static String traitName(String material, String part) {
        MaterialInfo info = MATERIALS.get(material);
        String traitId = info != null ? info.traits().get(part) : null;
        TraitInfo trait = traitId != null ? TRAITS.get(traitId) : null;
        return trait != null ? trait.name() : null;
    }

    public static java.util.List<String> traitLore(String material, String part) {
        MaterialInfo info = MATERIALS.get(material);
        String traitId = info != null ? info.traits().get(part) : null;
        TraitInfo trait = traitId != null ? TRAITS.get(traitId) : null;
        return trait != null ? trait.lore() : java.util.List.of();
    }

    public static int materialCount() {
        return MATERIALS.size();
    }

    public static int traitCount() {
        return TRAITS.size();
    }

    /** Referential integrity checks for the generated upstream metadata. */
    public static java.util.List<String> validate() {
        java.util.List<String> errors = new java.util.ArrayList<>();
        for (Map.Entry<String, MaterialInfo> entry : MATERIALS.entrySet()) {
            for (Map.Entry<String, String> trait : entry.getValue().traits().entrySet()) {
                if (!TRAITS.containsKey(trait.getValue())) {
                    errors.add("tinker material " + entry.getKey() + " references unknown "
                            + trait.getKey() + " trait " + trait.getValue());
                }
            }
        }
        return errors;
    }
}
