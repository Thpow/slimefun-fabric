package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;

/**
 * Slimefun items are plain vanilla stacks carrying a {@code slimefun_id}
 * in the {@code minecraft:custom_data} component, so they keep their
 * identity for vanilla clients and across restarts without any
 * custom registries.
 */
public final class SlimefunItems {

    private static final String ID_KEY = "slimefun_id";

    public record SfItem(
            String id,
            Item base,
            Component name,
            List<Component> lore,
            String texture,
            Map<String, Integer> enchantments,
            List<Effect> effects,
            List<Effect> armorEffects,
            String itemClass,
            int radioactive,
            String edible,
            boolean unbreakable,
            int hunger) {

        /** A potion-style effect granted when this item is consumed or worn. */
        public record Effect(String id, int duration, int level) {}
    }

    /** Set once the server registry is available; needed to resolve enchantment holders. */
    public static net.minecraft.core.HolderLookup.Provider registryAccess;

    private static final Map<String, SfItem> ITEMS = new LinkedHashMap<>();
    private static final Map<String, Integer> MODEL_DATA = new HashMap<>();

    public static void init() {
        // model_data.json: Slimefun id -> CustomModelData int for community
        // resource packs (xMikux's item-models.yml, converted at build time).
        try (var in = SlimefunItems.class.getResourceAsStream("/slimefun/model_data.json")) {
            if (in != null) {
                JsonObject md = com.google.gson.JsonParser
                        .parseReader(new java.io.InputStreamReader(in, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                for (Map.Entry<String, JsonElement> e : md.entrySet()) {
                    MODEL_DATA.put(e.getKey(), e.getValue().getAsInt());
                }
            }
        } catch (java.io.IOException e) {
            SlimefunMod.LOGGER.warn("Failed to load model_data.json", e);
        }
        for (Map.Entry<String, JsonElement> e : SlimefunData.items.entrySet()) {
            String id = e.getKey();
            JsonObject def = e.getValue().getAsJsonObject();
            Item base = BuiltInRegistries.ITEM.getValue(
                    Identifier.withDefaultNamespace(def.get("base").getAsString().toLowerCase()));
            if (base == null || base == Items.AIR) {
                SlimefunMod.LOGGER.warn("Item {}: base '{}' does not exist, "
                        + "falling back to SLIME_BALL",
                        id, def.get("base").getAsString());
                base = Items.SLIME_BALL;
            }
            Component name = styled(def.has("name_en")
                    ? def.getAsJsonObject("name_en") : def.getAsJsonObject("name"));
            List<Component> lore = new ArrayList<>();
            JsonArray loreArr = def.has("lore_en")
                    ? def.getAsJsonArray("lore_en")
                    : def.has("lore") ? def.getAsJsonArray("lore") : null;
            if (loreArr != null) {
                for (JsonElement l : loreArr) {
                    lore.add(styled(l.getAsJsonObject()));
                }
            }
            String texture = def.has("texture") ? def.get("texture").getAsString() : null;
            Map<String, Integer> enchants = new LinkedHashMap<>();
            if (def.has("enchantments")) {
                for (JsonElement en : def.getAsJsonArray("enchantments")) {
                    JsonObject eo = en.getAsJsonObject();
                    enchants.put(eo.get("id").getAsString(), eo.get("lvl").getAsInt());
                }
            }
            List<SfItem.Effect> effects = new ArrayList<>();
            if (def.has("effects")) {
                for (JsonElement ef : def.getAsJsonArray("effects")) {
                    JsonObject fo = ef.getAsJsonObject();
                    String effId = fo.has("effect") ? fo.get("effect").getAsString()
                            : fo.has("id") ? fo.get("id").getAsString() : null;
                    if (effId != null && fo.has("duration") && fo.has("level")) {
                        effects.add(new SfItem.Effect(
                                effId, fo.get("duration").getAsInt(), fo.get("level").getAsInt()));
                    }
                }
            }
            List<SfItem.Effect> armorEffects = new ArrayList<>();
            if (def.has("armor_effects")) {
                for (JsonElement ef : def.getAsJsonArray("armor_effects")) {
                    JsonObject fo = ef.getAsJsonObject();
                    String effId = fo.has("effect") ? fo.get("effect").getAsString()
                            : fo.has("id") ? fo.get("id").getAsString() : null;
                    if (effId != null && fo.has("duration") && fo.has("level")) {
                        armorEffects.add(new SfItem.Effect(
                                effId, fo.get("duration").getAsInt(), fo.get("level").getAsInt()));
                    }
                }
            }
            String itemClass = def.has("class") ? def.get("class").getAsString() : null;
            boolean unbreakable = def.has("unbreakable") && def.get("unbreakable").getAsBoolean();
            int radioactive = def.has("radioactive")
                    ? def.get("radioactive").getAsInt() : 0;
            String edible = null;
            if (def.has("edible")) {
                edible = def.get("edible").getAsJsonPrimitive().isBoolean()
                        ? (def.get("edible").getAsBoolean() ? "food" : null)
                        : def.get("edible").getAsString();
            }
            // upstream ExoticGarden CustomFood hunger values survive in the
            // extraction's visible lore lines ("Restores X Hunger", X in full
            // shanks) — nutrition is half-shanks, so double it. -1 = unspecified.
            int hunger = -1;
            if (loreArr != null) {
                for (JsonElement l : loreArr) {
                    var m = java.util.regex.Pattern.compile("Restores\s+([0-9.]+)\s*Hunger")
                            .matcher(flattenText(l.getAsJsonObject()));
                    if (m.find()) {
                        hunger = Math.round(Float.parseFloat(m.group(1)) * 2);
                        break;
                    }
                }
            }
            ITEMS.put(id, new SfItem(
                    id, base, name, lore, texture, enchants, effects, armorEffects,
                    itemClass, radioactive, edible, unbreakable, hunger));
        }
    }

    public static Component styled(JsonObject o) {
        if (o.has("parts")) {
            var comp = Component.empty();
            for (JsonElement p : o.getAsJsonArray("parts")) {
                comp.append(styled(p.getAsJsonObject()));
            }
            return comp;
        }
        Style style = Style.EMPTY.withItalic(false);
        if (o.has("color")) {
            style = style.withColor(TextColor.fromRgb(o.get("color").getAsInt()));
        }
        if (o.has("bold") && o.get("bold").getAsBoolean()) {
            style = style.withBold(true);
        }
        if (o.has("obfuscated") && o.get("obfuscated").getAsBoolean()) {
            style = style.withObfuscated(true);
        }
        if (o.has("italic") && o.get("italic").getAsBoolean()) {
            style = style.withItalic(true);
        }
        return Component.literal(o.get("text").getAsString()).setStyle(style);
    }

    /** Plain-text flattening of the structured lore JSON (parts-recursive). */
    private static String flattenText(JsonObject o) {
        StringBuilder sb = new StringBuilder();
        if (o.has("text")) {
            sb.append(o.get("text").getAsString());
        }
        if (o.has("parts")) {
            for (JsonElement p : o.getAsJsonArray("parts")) {
                sb.append(flattenText(p.getAsJsonObject()));
            }
        }
        return sb.toString();
    }

    public static int count() {
        return ITEMS.size();
    }

    public static Iterable<SfItem> all() {
        return ITEMS.values();
    }

    public static java.util.Set<String> ids() {
        return ITEMS.keySet();
    }

    public static SfItem get(String id) {
        return ITEMS.get(id);
    }

    /** Disabled for normal play: admin-banned or its addon pack is toggled off.
     * {@code /sf give} intentionally bypasses this. */
    public static boolean disabledFor(net.minecraft.server.MinecraftServer server, String sfId) {
        if (sfId == null) {
            return false;
        }
        return Addons.disabled(sfId) || SlimefunStorage.get(server).isBanned(sfId);
    }

    private static void setWeaponAttributes(ItemStack stack, double damage) {
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                        Identifier.withDefaultNamespace("base_attack_damage"), damage,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(
                        Identifier.withDefaultNamespace("base_attack_speed"), -2.4,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build());
    }

    public static ItemStack stack(String id) {
        return stack(id, 1);
    }

    public static ItemStack stack(String id, int count) {
        id = canonicalId(id);
        SfItem def = ITEMS.get(id);
        if (def == null) {
            throw new IllegalArgumentException("Unknown Slimefun item: " + id);
        }

        ItemStack stack = new ItemStack(def.base(), count);
        if ("VanillaItem".equals(def.itemClass())) {
            return stack;
        }
        if ("PAXEL".equals(id)) {
            FluffyMachinesTools.configurePaxel(stack);
        }
        switch (id) {
            case "BATTLE_AXE" -> setWeaponAttributes(stack, 8);
            case "OSMIUM_SWORD" -> setWeaponAttributes(stack, 9);
            case "ENERGY_BLADE" -> setWeaponAttributes(stack, 13);
            default -> {}
        }
        stack.set(DataComponents.CUSTOM_NAME, def.name());
        if (!def.lore().isEmpty()) {
            stack.set(DataComponents.LORE, new ItemLore(def.lore()));
        }

        // J8: tier-framed tooltips. slimefun:t<N> resolves to nine-slice
        // tooltip sprites in the pack; vanilla clients without it ignore the
        // component (visible-component rule satisfied — no hidden state).
        var look = com.slimefun.fabric.horizons.Visuals.of(id);
        if (look != null) {
            stack.set(DataComponents.TOOLTIP_STYLE,
                    net.minecraft.resources.Identifier.parse("slimefun:t" + look.tier()));
        }

        CompoundTag tag = new CompoundTag();
        tag.putString(ID_KEY, id);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

        if (def.texture() != null && def.base() == Items.PLAYER_HEAD) {
            stack.set(DataComponents.PROFILE, headProfile(def.texture()));
        }
        // SNH worn armor (art direction 2.4): gear pieces listed in visual.json
        // equipmentAsset re-point their equippable component's asset to a
        // pack-shipped equipment asset, keeping slot/sound/flags of the base.
        String equipAsset = com.slimefun.fabric.horizons.Visuals.equipmentAsset(id);
        if (equipAsset != null) {
            net.minecraft.world.item.equipment.Equippable baseEquippable =
                    stack.get(DataComponents.EQUIPPABLE);
            if (baseEquippable != null) {
                net.minecraft.resources.Identifier assetId =
                        net.minecraft.resources.Identifier.parse(equipAsset);
                net.minecraft.world.item.equipment.Equippable rebuilt =
                        net.minecraft.world.item.equipment.Equippable.builder(baseEquippable.slot())
                        .setEquipSound(baseEquippable.equipSound())
                        .setAsset(net.minecraft.resources.ResourceKey.create(
                                net.minecraft.world.item.equipment.EquipmentAssets.ROOT_ID, assetId))
                        .setDispensable(baseEquippable.dispensable())
                        .setSwappable(baseEquippable.swappable())
                        .setDamageOnHurt(baseEquippable.damageOnHurt())
                        .setEquipOnInteract(baseEquippable.equipOnInteract())
                        .setCanBeSheared(baseEquippable.canBeSheared())
                        .setShearingSound(baseEquippable.shearingSound())
                        .build();
                stack.set(DataComponents.EQUIPPABLE, rebuilt);
            }
        }
        if (def.unbreakable()) {
            stack.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
        }
        Integer modelData = MODEL_DATA.get(id);
        if (modelData != null) {
            stack.set(DataComponents.CUSTOM_MODEL_DATA,
                    new net.minecraft.world.item.component.CustomModelData(
                            List.of((float) modelData), List.of(), List.of(), List.of()));
        }
        // Potion-family bases with declared effects get them as potion_contents:
        // vanilla applies them on drink finish and on splash impact natively.
        boolean potionBase = def.base() == Items.POTION || def.base() == Items.SPLASH_POTION
                || def.base() == Items.LINGERING_POTION;
        if (potionBase && !def.effects().isEmpty()) {
            List<net.minecraft.world.effect.MobEffectInstance> custom = new ArrayList<>();
            for (SfItem.Effect eff : def.effects()) {
                BuiltInRegistries.MOB_EFFECT
                        .get(Identifier.withDefaultNamespace(eff.id()))
                        .ifPresent(type -> custom.add(
                                new net.minecraft.world.effect.MobEffectInstance(
                                        type, eff.duration(), eff.level() - 1)));
            }
            stack.set(DataComponents.POTION_CONTENTS,
                    new net.minecraft.world.item.alchemy.PotionContents(
                            java.util.Optional.empty(), java.util.Optional.empty(),
                            custom, java.util.Optional.empty()));
        }
        // Edible items on non-consumable bases (SLIME_BALL juices, PLAYER_HEAD
        // foods, etc.) need the component so they can actually be eaten/drunk;
        // finishUsingItem then fires Consumables.onFinishUsing -> effects.
        // Splash/lingering bases are thrown, not consumed — don't add it there.
        if (CultivationFood.handles(id)) {
            stack.remove(DataComponents.CONSUMABLE);
            stack.remove(DataComponents.FOOD);
        } else if (!potionBase && def.base().components().get(DataComponents.CONSUMABLE) == null) {
            if (!com.slimefun.fabric.addons.ClayTechFood.handles(def.id())) {
                if ("Juice".equals(def.itemClass()) || "drink".equals(def.edible())) {
                    stack.set(DataComponents.CONSUMABLE,
                            net.minecraft.world.item.component.Consumables.DEFAULT_DRINK);
                } else if (!def.effects().isEmpty() || "food".equals(def.edible())) {
                    stack.set(DataComponents.CONSUMABLE,
                            net.minecraft.world.item.component.Consumables.DEFAULT_FOOD);
                }
            }
            if (def.edible() != null) {
                // Modest nutrition so plain foods restore hunger; drinks stay
                // always-consumable like vanilla's honey bottle.
                boolean drink = "drink".equals(def.edible());
                int nutrition = def.hunger() >= 0 ? def.hunger() : (drink ? 1 : 4);
                stack.set(DataComponents.FOOD, new net.minecraft.world.food.FoodProperties(
                        nutrition, drink ? 0.1f : 0.3f, drink));
            }
        }
        if (!def.enchantments().isEmpty() && registryAccess != null) {
            var lookup = registryAccess.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
            var mutable = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                    net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
            for (Map.Entry<String, Integer> en : def.enchantments().entrySet()) {
                lookup.get(net.minecraft.resources.ResourceKey.create(
                                net.minecraft.core.registries.Registries.ENCHANTMENT,
                                Identifier.withDefaultNamespace(en.getKey())))
                        .ifPresent(h -> mutable.set(h, en.getValue()));
            }
            stack.set(stack.is(Items.ENCHANTED_BOOK) ? DataComponents.STORED_ENCHANTMENTS
                    : DataComponents.ENCHANTMENTS, mutable.toImmutable());
        }
        if (id.startsWith("SUPREME_")) {
            SupremeMobTechCards.normalizeMobTech(stack);
            SupremeGearAbilities.normalizeGear(stack);
        }
        return stack;
    }

    /**
     * HeadTexture hashes are the filename of textures.minecraft.net/texture/&lt;hash&gt;;
     * a skull needs that wrapped as a base64 textures property on a profile.
     */
    static net.minecraft.world.item.component.ResolvableProfile headProfile(String hash) {
        String url = "https://textures.minecraft.net/texture/" + hash;
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}";
        String value = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        // authlib>=10: GameProfile is a record; properties() is immutable.
        // Build a mutable backing multimap and hand it in via the 3-arg ctor.
        var props = com.google.common.collect.LinkedHashMultimap
                .<String, Property>create();
        props.put("textures", new Property("textures", value));
        GameProfile profile = new GameProfile(
                UUID.nameUUIDFromBytes(hash.getBytes(StandardCharsets.UTF_8)),
                "Slimefun", new com.mojang.authlib.properties.PropertyMap(props));
        return net.minecraft.world.item.component.ResolvableProfile.createResolved(profile);
    }

    /** @return the Slimefun id stored on this stack, or null for plain vanilla items. */
    public static String idOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }

        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }

        String id = data.copyTag().getStringOr(ID_KEY, "");
        return id.isEmpty() ? null : canonicalId(id);
    }

    public static String canonicalId(String id) {
        return switch (id) {
            case "DYNATECH_ITEM_BAND_HASTE" -> "DYNATECH_HASTE_ITEM_BAND";
            case "DYNATECH_ITEM_BAND_HEALTH" -> "DYNATECH_HEALTH_ITEM_BAND";
            case "DYNATECH_GROWTH_CHAMBER_END" -> "DYNATECH_END_GROWTH_CHAMBER";
            case "DYNATECH_GROWTH_CHAMBER_NETHER" -> "DYNATECH_NETHER_GROWTH_CHAMBER";
            case "DYNATECH_GROWTH_CHAMBER_OCEAN" -> "DYNATECH_OCEAN_GROWTH_CHAMBER";
            case "DYNATECH_GROWTH_CHAMBER_MK2" -> "DYNATECH_GROWTH_CHAMBER_MARK_2";
            case "DYNATECH_GROWTH_CHAMBER_MK2_END" -> "DYNATECH_END_GROWTH_CHAMBER_MARK_2";
            case "DYNATECH_GROWTH_CHAMBER_MK2_NETHER" -> "DYNATECH_NETHER_GROWTH_CHAMBER_MARK_2";
            case "DYNATECH_GROWTH_CHAMBER_MK2_OCEAN" -> "DYNATECH_OCEAN_GROWTH_CHAMBER_MARK_2";
            case "MUSHROOM_COW_SOUL_JAR" -> "MOOSHROOM_SOUL_JAR";
            case "FILLED_MUSHROOM_COW_SOUL_JAR" -> "FILLED_MOOSHROOM_SOUL_JAR";
            case "MUSHROOM_COW_BROKEN_SPAWNER" -> "MOOSHROOM_BROKEN_SPAWNER";
            case "SUPREME_SIMPLE_BEE" -> "SUPREME_SIMPLE_BEE_0";
            case "SUPREME_SIMPLE_GOLEM" -> "SUPREME_SIMPLE_GOLEM_0";
            case "SUPREME_SIMPLE_ZOMBIE" -> "SUPREME_SIMPLE_ZOMBIE_0";
            case null, default -> id;
        };
    }

    /** Merge custom data onto a stack without wiping existing keys. Every write to
     *  an item that carries a slimefun id MUST go through here — a wholesale
     *  CustomData.of replace erases slimefun_id and the item permanently turns
     *  vanilla (the storage-unit placement blocker class). */
    public static void mergeData(ItemStack stack, java.util.function.Consumer<net.minecraft.nbt.CompoundTag> writer) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        net.minecraft.nbt.CompoundTag tag = data != null
                ? data.copyTag().copy() : new net.minecraft.nbt.CompoundTag();
        writer.accept(tag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** Replace the Slimefun id stored on this stack, preserving any other custom data. */
    public static void setId(ItemStack stack, String id) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        net.minecraft.nbt.CompoundTag tag = data != null
                ? data.copyTag().copy() : new net.minecraft.nbt.CompoundTag();
        tag.putString(ID_KEY, id);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
