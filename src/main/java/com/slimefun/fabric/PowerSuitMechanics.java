package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * A source-verified, deliberately small Power Suit port.
 *
 * <p>Upstream references:
 * <ul>
 *   <li>{@code PowerSuit}: armor-piece identity, 1000 J max charge, installed-module array:
 *       https://github.com/Seggan/SlimefunWarfare/blob/master/src/main/java/io/github/seggan/slimefunwarfare/items/powersuits/PowerSuit.java</li>
 *   <li>{@code Module}: allowed armor pieces, effects and per-use joules:
 *       https://github.com/Seggan/SlimefunWarfare/blob/master/src/main/java/io/github/seggan/slimefunwarfare/items/powersuits/Module.java</li>
 *   <li>{@code ModuleManipulator}: accepts modules only when unrestricted or matching the suit piece:
 *       https://github.com/Seggan/SlimefunWarfare/blob/master/src/main/java/io/github/seggan/slimefunwarfare/items/powersuits/ModuleManipulator.java</li>
 *   <li>{@code SlimefunWarfare#process}: 21-tick effects, module energy drain, auxiliary generation
 *       and 5 J baseline charge per armor piece every 20 ticks:
 *       https://github.com/Seggan/SlimefunWarfare/blob/master/src/main/java/io/github/seggan/slimefunwarfare/SlimefunWarfare.java</li>
 * </ul>
 *
 * <p>New module state and charge are stored only in vanilla-visible lore. This intentionally
 * avoids adding hidden custom item data; the existing {@code slimefun_id} identity remains
 * owned by {@link SlimefunItems}.
 */
public final class PowerSuitMechanics {

    private static final String MODULE_PREFIX = "Installed Power Suit Module: ";
    private static final String CHARGE_PREFIX = "⚡ Power Suit Charge: ";
    private static final float MAX_CHARGE = 1000.0f;
    private static final int EFFECT_TICKS = 21;
    private static final int TICK_INTERVAL = 20;

    private record ModuleSpec(String id, EquipmentSlot allowedSlot, String effect, int amplifier, float cost) {}

    // Slot, potion amplifier (Minecraft is zero-based), and cost match upstream Module.java.
    private static final List<ModuleSpec> MODULES = List.of(
            new ModuleSpec("LIFE_SUPPORT", EquipmentSlot.CHEST, "regeneration", 2, 5),
            new ModuleSpec("HEAT_SINKS", EquipmentSlot.CHEST, "fire_resistance", 0, 1),
            new ModuleSpec("HYDRAULICS", EquipmentSlot.CHEST, "strength", 1, 3),
            new ModuleSpec("ENERGY_SHIELD", EquipmentSlot.CHEST, "resistance", 2, 3),
            new ModuleSpec("AQUAMASK", EquipmentSlot.HEAD, "conduit_power", 0, 2),
            new ModuleSpec("ELECTRONIC_SPRINGS", EquipmentSlot.LEGS, "jump_boost", 1, 3),
            new ModuleSpec("MINI_PISTONS", EquipmentSlot.CHEST, "haste", 3, 3),
            new ModuleSpec("AUXILIARY_GENERATOR", null, null, 0, 5));

    private PowerSuitMechanics() {}

    /**
     * Register the alternative installation interaction and server-side suit tick.
     * Hold a suit piece in the offhand and its module in the main hand, then use a block.
     */
    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer)) {
                return InteractionResult.PASS;
            }
            ItemStack suit = player.getOffhandItem();
            ItemStack module = player.getMainHandItem();
            if (install(suit, module)) {
                String installedModuleId = SlimefunItems.idOf(module);
                module.shrink(1);
                SlimefunItems.SfItem installedModule = SlimefunItems.get(installedModuleId);
                String moduleName = installedModule == null
                        ? installedModuleId : installedModule.name().getString();
                player.sendSystemMessage(Component.literal("Installed " + moduleName + " on the Power Suit."));
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % TICK_INTERVAL != 0) {
                return;
            }
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                for (EquipmentSlot slot : new EquipmentSlot[] {
                    EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
                }) {
                    processPiece(player, slot, player.getItemBySlot(slot));
                }
            }
        });
    }

    /**
     * Install one module using client-visible lore as the persistent module list.
     *
     * @return true when the module is recognized and is compatible with this suit piece
     */
    public static boolean install(ItemStack suit, ItemStack moduleStack) {
        String suitId = SlimefunItems.idOf(suit);
        String moduleId = SlimefunItems.idOf(moduleStack);
        EquipmentSlot suitSlot = suitSlot(suitId);
        ModuleSpec module = module(moduleId);
        if (suitSlot == null || module == null
                || (module.allowedSlot() != null && module.allowedSlot() != suitSlot)) {
            return false;
        }

        List<Component> lore = lore(suit);
        lore.add(Component.literal(MODULE_PREFIX + module.id()));
        suit.set(DataComponents.LORE, new ItemLore(lore));
        return true;
    }

    /** Charge is shown in item lore so clients can inspect it without custom data. */
    public static float charge(ItemStack suit) {
        for (Component line : lore(suit)) {
            String text = line.getString();
            if (text.startsWith(CHARGE_PREFIX)) {
                String value = text.substring(CHARGE_PREFIX.length());
                int slash = value.indexOf('/');
                return parseCharge(slash < 0 ? value : value.substring(0, slash));
            }
            // Read the vanilla-visible initial charge lore shipped with the Warfare armor.
            if (text.matches("\\s*[0-9.]+\\s*/\\s*1000\\s*J\\s*")) {
                return parseCharge(text.substring(0, text.indexOf('/')).trim());
            }
        }
        return 0;
    }

    /** Update only visible lore; clamps to the upstream 1000 J capacity. */
    public static void setCharge(ItemStack suit, float charge) {
        float bounded = Math.max(0, Math.min(MAX_CHARGE, charge));
        List<Component> lore = lore(suit);
        lore.removeIf(line -> line.getString().startsWith(CHARGE_PREFIX)
                || line.getString().matches("\\s*[0-9.]+\\s*/\\s*1000\\s*J\\s*"));
        lore.add(Component.literal(CHARGE_PREFIX + formatCharge(bounded) + " / 1000 J"));
        suit.set(DataComponents.LORE, new ItemLore(lore));
    }

    /** Exposed for focused tests and callers that need to display compatibility. */
    public static boolean isAllowed(String moduleId, EquipmentSlot suitSlot) {
        ModuleSpec module = module(moduleId);
        return module != null && (module.allowedSlot() == null || module.allowedSlot() == suitSlot);
    }

    public static boolean wearsFullSuit(ServerPlayer player) {
        return suitSlot(SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.HEAD))) == EquipmentSlot.HEAD
                && suitSlot(SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.CHEST))) == EquipmentSlot.CHEST
                && suitSlot(SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.LEGS))) == EquipmentSlot.LEGS
                && suitSlot(SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.FEET))) == EquipmentSlot.FEET;
    }

    private static void processPiece(ServerPlayer player, EquipmentSlot slot, ItemStack suit) {
        if (suitSlot(SlimefunItems.idOf(suit)) != slot) {
            return;
        }
        List<String> installed = moduleIds(suit);
        for (String moduleId : installed) {
            ModuleSpec module = module(moduleId);
            if (module == null) {
                continue;
            }
            if (module.id().equals("AUXILIARY_GENERATOR")) {
                setCharge(suit, charge(suit) + module.cost());
            } else if (module.effect() != null && charge(suit) >= module.cost()) {
                var effect = BuiltInRegistries.MOB_EFFECT
                        .get(Identifier.withDefaultNamespace(module.effect())).orElse(null);
                if (effect != null) {
                    player.addEffect(new MobEffectInstance(effect, EFFECT_TICKS, module.amplifier(),
                            true, false, true));
                    setCharge(suit, charge(suit) - module.cost());
                }
            }
        }
        // Upstream calls addItemCharge(stack, 5) once per worn piece every 20 ticks.
        setCharge(suit, charge(suit) + 5);
    }

    private static List<String> moduleIds(ItemStack suit) {
        List<String> result = new ArrayList<>();
        for (Component line : lore(suit)) {
            String text = line.getString();
            if (text.startsWith(MODULE_PREFIX)) {
                result.add(text.substring(MODULE_PREFIX.length()));
            }
        }
        return result;
    }

    private static List<Component> lore(ItemStack stack) {
        ItemLore current = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        return new ArrayList<>(current.lines());
    }

    private static EquipmentSlot suitSlot(String id) {
        if (id == null) {
            return null;
        }
        return switch (id) {
            case "POWER_SUIT_HELMET" -> EquipmentSlot.HEAD;
            case "POWER_SUIT_CHESTPLATE" -> EquipmentSlot.CHEST;
            case "POWER_SUIT_LEGGINGS" -> EquipmentSlot.LEGS;
            case "POWER_SUIT_BOOTS" -> EquipmentSlot.FEET;
            default -> null;
        };
    }

    private static ModuleSpec module(String id) {
        if (id == null) {
            return null;
        }
        for (ModuleSpec spec : MODULES) {
            if (spec.id().equals(id)) {
                return spec;
            }
        }
        return null;
    }

    private static float parseCharge(String value) {
        try {
            return Float.parseFloat(value.trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static String formatCharge(float value) {
        return value == (int) value ? Integer.toString((int) value) : Float.toString(value);
    }
}
